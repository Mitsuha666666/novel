package com.java2nb.novel.vo;

import lombok.Data;

/**
 * 推荐/榜单书籍
 */
@Data
public class RecommendBookVO {

    private Long id;

    private String bookName;

    private String picUrl;

    private String authorName;

    private Integer catId;

    private String catName;

    private String bookDesc;

    private Long visitCount;

    /**
     * 推荐分或热度值
     */
    private Double score;

    /**
     * 推荐理由
     */
    private String reason;
}
