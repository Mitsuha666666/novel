package com.java2nb.novel.controller;

import com.java2nb.novel.core.bean.UserDetails;
import com.java2nb.novel.service.RecommendService;
import com.java2nb.novel.vo.RecommendBookVO;
import io.github.xxyopen.model.resp.RestResult;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 个性化推荐与实时榜单
 */
@RestController
@RequestMapping("recommend")
@RequiredArgsConstructor
public class RecommendController extends BaseController {

    private final RecommendService recommendService;

    /**
     * 猜你喜欢：登录用户走 ItemCF，未登录走热门
     */
    @GetMapping("list")
    public RestResult<List<RecommendBookVO>> list(
        @RequestParam(value = "size", defaultValue = "10") int size, HttpServletRequest request) {
        UserDetails user = getUserDetails(request);
        return RestResult.ok(recommendService.recommend(user == null ? null : user.getId(), size));
    }

    /**
     * 实时点击榜：period = hour / day / week
     */
    @GetMapping("rank")
    public RestResult<List<RecommendBookVO>> rank(
        @RequestParam(value = "period", defaultValue = "day") String period,
        @RequestParam(value = "size", defaultValue = "10") int size) {
        return RestResult.ok(recommendService.listRank(period, size));
    }
}
