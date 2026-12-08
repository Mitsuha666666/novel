package com.java2nb.novel.entity;

import lombok.Data;

/**
 * ItemCF 物品相似度
 */
@Data
public class ItemSimilarity {

    private Long itemId;

    private Long similarItemId;

    private Double score;
}
