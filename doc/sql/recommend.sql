CREATE TABLE IF NOT EXISTS `recommend_item_similarity`
(
    `id`              bigint NOT NULL AUTO_INCREMENT,
    `item_id`         bigint NOT NULL COMMENT '物品ID（书籍ID）',
    `similar_item_id` bigint NOT NULL COMMENT '相似物品ID',
    `score`           double NOT NULL COMMENT '余弦相似度',
    `update_time`     datetime NOT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_item_similar` (`item_id`, `similar_item_id`),
    KEY `idx_item_score` (`item_id`, `score`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='ItemCF物品相似度矩阵';
