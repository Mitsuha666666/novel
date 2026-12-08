package com.java2nb.novel.mapper;

import com.java2nb.novel.entity.Book;
import com.java2nb.novel.entity.ItemSimilarity;
import lombok.Data;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 推荐模块数据访问
 */
public interface RecommendMapper {

    @Data
    class BehaviorRow {

        private Long userId;

        private Long bookId;

        private Double weight;
    }

    String BEHAVIOR_UNION =
        "SELECT user_id, book_id, 1.0 AS weight, create_time FROM user_read_history WHERE user_id IS NOT NULL " +
            "UNION ALL SELECT user_id, book_id, 3.0 AS weight, create_time FROM user_bookshelf WHERE user_id IS NOT NULL " +
            "UNION ALL SELECT create_user_id AS user_id, book_id, 5.0 AS weight, create_time FROM book_comment " +
            "WHERE create_user_id IS NOT NULL AND audit_status = 0 " +
            "UNION ALL SELECT user_id, book_id, 5.0 AS weight, create_time FROM user_buy_record " +
            "WHERE user_id IS NOT NULL AND book_id IS NOT NULL";

    @Select("SELECT user_id, book_id, weight FROM (" + BEHAVIOR_UNION + ") t")
    List<BehaviorRow> selectAllBehaviors();

    @Select("SELECT user_id, book_id, weight FROM (" +
        "SELECT user_id, book_id, 1.0 AS weight, create_time FROM user_read_history WHERE user_id = #{userId} " +
        "UNION ALL SELECT user_id, book_id, 3.0 AS weight, create_time FROM user_bookshelf WHERE user_id = #{userId} " +
        "UNION ALL SELECT create_user_id AS user_id, book_id, 5.0 AS weight, create_time FROM book_comment " +
        "WHERE create_user_id = #{userId} AND audit_status = 0 " +
        "UNION ALL SELECT user_id, book_id, 5.0 AS weight, create_time FROM user_buy_record " +
        "WHERE user_id = #{userId} AND book_id IS NOT NULL" +
        ") t ORDER BY create_time DESC LIMIT #{limit}")
    List<BehaviorRow> selectRecentBehaviors(@Param("userId") Long userId, @Param("limit") int limit);

    @Select("SELECT DISTINCT book_id FROM (" +
        "SELECT book_id FROM user_read_history WHERE user_id = #{userId} " +
        "UNION ALL SELECT book_id FROM user_bookshelf WHERE user_id = #{userId} " +
        "UNION ALL SELECT book_id FROM book_comment WHERE create_user_id = #{userId} " +
        "UNION ALL SELECT book_id FROM user_buy_record WHERE user_id = #{userId}" +
        ") t WHERE book_id IS NOT NULL")
    List<Long> selectUserBookIds(@Param("userId") Long userId);

    @Select("<script>SELECT item_id, similar_item_id, score FROM recommend_item_similarity WHERE item_id IN " +
        "<foreach collection='itemIds' item='id' open='(' separator=',' close=')'>#{id}</foreach> " +
        "ORDER BY item_id, score DESC</script>")
    List<ItemSimilarity> selectSimilarity(@Param("itemIds") List<Long> itemIds);

    @Select("SELECT COUNT(*) FROM recommend_item_similarity")
    int countSimilarity();

    @Delete("DELETE FROM recommend_item_similarity")
    void clearSimilarity();

    @Insert("<script>INSERT INTO recommend_item_similarity(item_id, similar_item_id, score, update_time) VALUES " +
        "<foreach collection='list' item='it' separator=','>" +
        "(#{it.itemId}, #{it.similarItemId}, #{it.score}, NOW())</foreach></script>")
    void batchInsertSimilarity(@Param("list") List<ItemSimilarity> list);

    @Select("<script>SELECT id, cat_id, cat_name, pic_url, book_name, author_name, book_desc, visit_count " +
        "FROM book WHERE status = 1 AND id IN " +
        "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach></script>")
    List<Book> selectOnlineBooksByIds(@Param("ids") List<Long> ids);

    @Select("SELECT id, cat_id, cat_name, pic_url, book_name, author_name, book_desc, visit_count " +
        "FROM book WHERE status = 1 ORDER BY visit_count DESC LIMIT #{limit}")
    List<Book> selectHotBooks(@Param("limit") int limit);
}
