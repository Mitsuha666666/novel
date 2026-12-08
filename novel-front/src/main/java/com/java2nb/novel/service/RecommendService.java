package com.java2nb.novel.service;

import com.java2nb.novel.vo.RecommendBookVO;

import java.util.List;

/**
 * 个性化推荐与实时榜单
 */
public interface RecommendService {

    /**
     * 个性化推荐；userId 为空时返回热门兜底
     */
    List<RecommendBookVO> recommend(Long userId, int size);

    /**
     * 实时点击榜，period：hour/day/week
     */
    List<RecommendBookVO> listRank(String period, int size);

    /**
     * 记录一次点击（写 Redis ZSet）
     */
    void recordClick(Long bookId);

    /**
     * 全量重建 ItemCF 相似度矩阵
     */
    int rebuildItemSimilarity();

    /**
     * 当前相似度记录数
     */
    int countSimilarity();
}
