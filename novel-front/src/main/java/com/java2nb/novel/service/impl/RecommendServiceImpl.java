package com.java2nb.novel.service.impl;

import com.java2nb.novel.core.cache.CacheService;
import com.java2nb.novel.entity.Book;
import com.java2nb.novel.entity.ItemSimilarity;
import com.java2nb.novel.mapper.RecommendMapper;
import com.java2nb.novel.service.RecommendService;
import com.java2nb.novel.vo.RecommendBookVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.WeekFields;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class RecommendServiceImpl implements RecommendService {

    private static final String RANK_HOUR_PREFIX = "rank:click:hour:";

    private static final String RANK_DAY_PREFIX = "rank:click:day:";

    private static final String RANK_WEEK_PREFIX = "rank:click:week:";

    private static final DateTimeFormatter HOUR_FMT = DateTimeFormatter.ofPattern("yyyyMMddHH");

    private static final DateTimeFormatter DAY_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private static final int SIMILAR_TOP_K = 20;

    private final RecommendMapper recommendMapper;

    private final StringRedisTemplate redisTemplate;

    private final CacheService cacheService;

    @Override
    public void recordClick(Long bookId) {
        if (bookId == null) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        String value = String.valueOf(bookId);
        String hourKey = RANK_HOUR_PREFIX + now.format(HOUR_FMT);
        String dayKey = RANK_DAY_PREFIX + now.format(DAY_FMT);
        String weekKey = RANK_WEEK_PREFIX + weekKey(now.toLocalDate());

        ZSetOperations<String, String> zSet = redisTemplate.opsForZSet();
        zSet.incrementScore(hourKey, value, 1);
        zSet.incrementScore(dayKey, value, 1);
        zSet.incrementScore(weekKey, value, 1);

        redisTemplate.expire(hourKey, Duration.ofHours(3));
        redisTemplate.expire(dayKey, Duration.ofDays(2));
        redisTemplate.expire(weekKey, Duration.ofDays(8));
    }

    @Override
    public List<RecommendBookVO> listRank(String period, int size) {
        String normalized = normalizePeriod(period);
        int limit = clamp(size, 1, 50);
        String cacheKey = "cache:recommend:rank:" + normalized + ":" + limit;
        List<RecommendBookVO> cached = cacheService.getList(cacheKey, RecommendBookVO.class);
        if (cached != null && !cached.isEmpty()) {
            return cached;
        }

        String key = switch (normalized) {
            case "hour" -> RANK_HOUR_PREFIX + LocalDateTime.now().format(HOUR_FMT);
            case "week" -> RANK_WEEK_PREFIX + weekKey(LocalDate.now());
            default -> RANK_DAY_PREFIX + LocalDate.now().format(DAY_FMT);
        };
        Set<ZSetOperations.TypedTuple<String>> tuples =
            redisTemplate.opsForZSet().reverseRangeWithScores(key, 0, limit - 1);

        List<RecommendBookVO> result = new ArrayList<>();
        if (tuples != null && !tuples.isEmpty()) {
            List<Long> ids = tuples.stream().map(t -> Long.valueOf(Objects.requireNonNull(t.getValue()))).toList();
            Map<Long, Book> books = toBookMap(recommendMapper.selectOnlineBooksByIds(ids));
            for (ZSetOperations.TypedTuple<String> tuple : tuples) {
                Book book = books.get(Long.valueOf(Objects.requireNonNull(tuple.getValue())));
                if (book == null) {
                    continue;
                }
                RecommendBookVO vo = toVO(book);
                vo.setScore(tuple.getScore());
                vo.setReason(rankReason(normalized));
                result.add(vo);
            }
        }
        if (result.isEmpty()) {
            result = hotBooks(limit, "全站热度榜");
        }
        cacheService.setObject(cacheKey, result, 60);
        return result;
    }

    @Override
    public List<RecommendBookVO> recommend(Long userId, int size) {
        int limit = clamp(size, 1, 30);
        if (userId == null) {
            String hotCacheKey = "cache:recommend:hot:" + limit;
            List<RecommendBookVO> hot = cacheService.getList(hotCacheKey, RecommendBookVO.class);
            if (hot != null && !hot.isEmpty()) {
                return hot;
            }
            hot = hotBooks(limit, "热门推荐");
            cacheService.setObject(hotCacheKey, hot, 60);
            return hot;
        }
        String cacheKey = "cache:recommend:user:" + userId + ":" + limit;
        List<RecommendBookVO> cached = cacheService.getList(cacheKey, RecommendBookVO.class);
        if (cached != null && !cached.isEmpty()) {
            return cached;
        }

        List<RecommendMapper.BehaviorRow> behaviors = recommendMapper.selectRecentBehaviors(userId, 50);
        if (behaviors.isEmpty()) {
            List<RecommendBookVO> hot = hotBooks(limit, "新用户热门推荐");
            cacheService.setObject(cacheKey, hot, 600);
            return hot;
        }

        Map<Long, Double> weights = new LinkedHashMap<>();
        for (RecommendMapper.BehaviorRow behavior : behaviors) {
            if (behavior.getBookId() != null && behavior.getWeight() != null) {
                weights.merge(behavior.getBookId(), behavior.getWeight(), Double::sum);
            }
        }
        Set<Long> readIds = new HashSet<>(recommendMapper.selectUserBookIds(userId));
        List<Long> sourceIds = new ArrayList<>(weights.keySet());
        Map<Long, Book> sourceBooks = toBookMap(recommendMapper.selectOnlineBooksByIds(sourceIds));

        Map<Long, List<ItemSimilarity>> similarityMap = recommendMapper.selectSimilarity(sourceIds).stream()
            .collect(Collectors.groupingBy(ItemSimilarity::getItemId));
        Map<Long, Double> scores = new HashMap<>();
        Map<Long, Long> sourceMap = new HashMap<>();
        for (Map.Entry<Long, Double> entry : weights.entrySet()) {
            List<ItemSimilarity> similarList = similarityMap.get(entry.getKey());
            if (similarList == null) {
                continue;
            }
            int count = 0;
            for (ItemSimilarity similar : similarList) {
                if (count++ >= SIMILAR_TOP_K) {
                    break;
                }
                Long candidate = similar.getSimilarItemId();
                if (readIds.contains(candidate)) {
                    continue;
                }
                scores.merge(candidate, similar.getScore() * entry.getValue(), Double::sum);
                sourceMap.putIfAbsent(candidate, entry.getKey());
            }
        }

        List<Long> topIds = scores.entrySet().stream()
            .sorted(Map.Entry.<Long, Double>comparingByValue().reversed())
            .limit(limit)
            .map(Map.Entry::getKey)
            .toList();
        Map<Long, Book> candidates = toBookMap(recommendMapper.selectOnlineBooksByIds(topIds));

        List<RecommendBookVO> result = new ArrayList<>();
        for (Long id : topIds) {
            Book book = candidates.get(id);
            if (book == null) {
                continue;
            }
            RecommendBookVO vo = toVO(book);
            vo.setScore(round(scores.get(id)));
            Book source = sourceBooks.get(sourceMap.get(id));
            vo.setReason(source == null ? "猜你喜欢" : "读过《" + source.getBookName() + "》的人也喜欢");
            result.add(vo);
        }

        if (result.size() < limit) {
            Set<Long> exclude = new HashSet<>(readIds);
            result.forEach(vo -> exclude.add(vo.getId()));
            for (RecommendBookVO vo : hotBooks(limit * 2, "热门推荐")) {
                if (result.size() >= limit) {
                    break;
                }
                if (exclude.add(vo.getId())) {
                    result.add(vo);
                }
            }
        }
        cacheService.setObject(cacheKey, result, 1800);
        return result;
    }

    @Override
    public int rebuildItemSimilarity() {
        long start = System.currentTimeMillis();
        List<RecommendMapper.BehaviorRow> rows = recommendMapper.selectAllBehaviors();

        Map<Long, Map<Long, Double>> userItems = new HashMap<>();
        for (RecommendMapper.BehaviorRow row : rows) {
            if (row.getUserId() == null || row.getBookId() == null || row.getWeight() == null) {
                continue;
            }
            userItems.computeIfAbsent(row.getUserId(), k -> new HashMap<>())
                .merge(row.getBookId(), row.getWeight(), Double::sum);
        }

        Map<Long, Map<Long, Double>> itemUsers = new HashMap<>();
        userItems.forEach((userId, items) ->
            items.forEach((itemId, weight) ->
                itemUsers.computeIfAbsent(itemId, k -> new HashMap<>()).put(userId, weight)));

        List<ItemSimilarity> similarities = new ArrayList<>();
        for (Map.Entry<Long, Map<Long, Double>> entry : itemUsers.entrySet()) {
            Long itemId = entry.getKey();
            Map<Long, Double> usersOfItem = entry.getValue();
            Map<Long, Double> dotProducts = new HashMap<>();
            for (Map.Entry<Long, Double> user : usersOfItem.entrySet()) {
                Map<Long, Double> itemsOfUser = userItems.get(user.getKey());
                if (itemsOfUser == null) {
                    continue;
                }
                for (Map.Entry<Long, Double> other : itemsOfUser.entrySet()) {
                    if (other.getKey().equals(itemId)) {
                        continue;
                    }
                    dotProducts.merge(other.getKey(), user.getValue() * other.getValue(), Double::sum);
                }
            }
            double normA = Math.sqrt(usersOfItem.values().stream().mapToDouble(v -> v * v).sum());
            List<ItemSimilarity> candidates = new ArrayList<>();
            for (Map.Entry<Long, Double> dot : dotProducts.entrySet()) {
                Map<Long, Double> usersOfOther = itemUsers.get(dot.getKey());
                if (usersOfOther == null) {
                    continue;
                }
                double normB = Math.sqrt(usersOfOther.values().stream().mapToDouble(v -> v * v).sum());
                if (normA <= 0 || normB <= 0) {
                    continue;
                }
                double similarity = dot.getValue() / (normA * normB);
                if (similarity <= 0) {
                    continue;
                }
                ItemSimilarity itemSimilarity = new ItemSimilarity();
                itemSimilarity.setItemId(itemId);
                itemSimilarity.setSimilarItemId(dot.getKey());
                itemSimilarity.setScore(round(similarity));
                candidates.add(itemSimilarity);
            }
            candidates.sort(Comparator.comparing(ItemSimilarity::getScore).reversed());
            similarities.addAll(candidates.subList(0, Math.min(SIMILAR_TOP_K, candidates.size())));
        }

        recommendMapper.clearSimilarity();
        for (int i = 0; i < similarities.size(); i += 500) {
            recommendMapper.batchInsertSimilarity(
                similarities.subList(i, Math.min(i + 500, similarities.size())));
        }
        log.info("ItemCF 重建完成：物品数={}，相似对={}，耗时={}ms",
            itemUsers.size(), similarities.size(), System.currentTimeMillis() - start);
        return similarities.size();
    }

    @Override
    public int countSimilarity() {
        return recommendMapper.countSimilarity();
    }

    private List<RecommendBookVO> hotBooks(int limit, String reason) {
        return recommendMapper.selectHotBooks(limit).stream().map(book -> {
            RecommendBookVO vo = toVO(book);
            vo.setScore(book.getVisitCount() == null ? 0D : book.getVisitCount().doubleValue());
            vo.setReason(reason);
            return vo;
        }).toList();
    }

    private Map<Long, Book> toBookMap(List<Book> books) {
        return books.stream().collect(Collectors.toMap(Book::getId, b -> b, (a, b) -> a));
    }

    private RecommendBookVO toVO(Book book) {
        RecommendBookVO vo = new RecommendBookVO();
        BeanUtils.copyProperties(book, vo);
        return vo;
    }

    private String normalizePeriod(String period) {
        if ("hour".equalsIgnoreCase(period) || "week".equalsIgnoreCase(period)) {
            return period.toLowerCase();
        }
        return "day";
    }

    private String rankReason(String period) {
        return switch (period) {
            case "hour" -> "小时飙升榜";
            case "week" -> "本周热读榜";
            default -> "今日热读榜";
        };
    }

    private String weekKey(LocalDate date) {
        WeekFields weekFields = WeekFields.ISO;
        return date.get(weekFields.weekBasedYear()) + "W"
            + String.format("%02d", date.get(weekFields.weekOfWeekBasedYear()));
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private double round(Double value) {
        if (value == null) {
            return 0D;
        }
        return Math.round(value * 10000D) / 10000D;
    }
}
