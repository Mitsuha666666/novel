package com.java2nb.novel.job;

import com.java2nb.novel.service.RecommendService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.CompletableFuture;

/**
 * ItemCF 相似度矩阵的初始化与定时重建
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RecommendJob implements ApplicationRunner {

    private final RecommendService recommendService;

    @Override
    public void run(ApplicationArguments args) {
        CompletableFuture.runAsync(() -> {
            try {
                if (recommendService.countSimilarity() == 0) {
                    recommendService.rebuildItemSimilarity();
                }
            } catch (Exception e) {
                log.error("推荐相似度初始化失败", e);
            }
        });
    }

    @Scheduled(cron = "0 0 3 * * ?")
    public void scheduledRebuild() {
        try {
            recommendService.rebuildItemSimilarity();
        } catch (Exception e) {
            log.error("推荐相似度定时重建失败", e);
        }
    }
}
