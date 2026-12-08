# novel-plus（二次开发版）

> **来源声明**
>
> 本项目基于开源项目 [novel-plus](https://github.com/201206030/novel-plus)（作者 201206030，Apache License 2.0）二次开发，仅用于个人学习与面试展示。原始代码版权归原作者所有，本仓库保留原始 `LICENSE` 文件。
>
> **本仓库的增量改动：**
>
> - 基于物品协同过滤（ItemCF）的个性化图书推荐模块
> - 基于 Redis ZSet 的实时阅读榜单
> - 推荐结果多级缓存与热点数据优化
> - 自写压测脚本 `tools/bench.js`（50 并发，统计 QPS / P50 / P95 / P99）

## 项目简介

novel-plus 是一套原创文学 CMS 系统，由前台门户、作家后台、平台后台和爬虫子系统构成，功能覆盖小说推荐、作品检索、排行榜、阅读、书评、书单、会员中心、作家专区等，支持多套前端模板、数据库分表与 TXT 两种内容存储方式、阅读主题切换和实时统计报表。

## 项目结构

```
novel-plus -- 父工程
├── novel-common    -- 通用模块
├── novel-front     -- 前台门户 & 作家后台
├── novel-crawl     -- 爬虫
├── novel-admin     -- 管理后台
└── templates       -- 前端模板
```

## 技术选型

| 技术 | 说明 |
|---------------------|-----------------------------------|
| Spring Boot         | 应用快速开发脚手架                 |
| MyBatis             | 持久层 ORM 框架                    |
| MyBatis Dynamic SQL | 动态 SQL                          |
| PageHelper          | 分页插件                           |
| Sharding-JDBC       | 代码层分库分表中间件               |
| JJWT                | JWT 登录支持                       |
| Spring Security     | 安全框架                           |
| Redis               | 缓存 / 实时榜单 / 分布式锁         |
| MySQL               | 数据库服务                         |
| Thymeleaf           | 服务端模板引擎                     |
| Layui               | 前端 UI 框架                       |
| Spring AI           | AI 写作功能（需自备模型 API Key）   |
| Docker              | 应用容器引擎                       |

## 我的改动

新增文件：

```
novel-common/src/main/java/com/java2nb/novel/entity/ItemSimilarity.java
novel-front/src/main/java/com/java2nb/novel/controller/RecommendController.java
novel-front/src/main/java/com/java2nb/novel/mapper/RecommendMapper.java
novel-front/src/main/java/com/java2nb/novel/service/RecommendService.java
novel-front/src/main/java/com/java2nb/novel/service/impl/RecommendServiceImpl.java
novel-front/src/main/java/com/java2nb/novel/vo/RecommendBookVO.java
doc/sql/recommend.sql
doc/sql/recommend_mock_data.sql
tools/bench.js
```

推荐模块的实现思路：

1. **离线构建相似度**：以用户对书籍的行为（收藏、阅读等加权评分）为单位构建物品向量，用余弦相似度计算书籍两两之间的相似度，保存到 `recommend_item_similarity` 表。
2. **在线召回**：根据用户最近行为取出候选物品，对候选物品的相似物品做加权累加，取 Top20 返回。
3. **缓存**：推荐结果按用户维度缓存，并设置合理的过期时间，避免每次请求都重新计算。

实时榜单基于 Redis ZSet：阅读行为发生时 `ZINCRBY` 累积分值，查询时 `ZREVRANGE` 取 TopN，配合定时任务与数据库对齐。

## 本地运行

1. 准备 MySQL（默认 `localhost:3306`，库名 `novel_plus`）与 Redis。
2. 执行 `doc/sql` 下的建表与初始化脚本。
3. 按需修改各模块 `application-*-dev.yml` 中的数据库、Redis 连接信息。
4. `mvn clean package` 后在 `novel-front` 模块启动应用，默认端口 `8083`。

> 支付（支付宝）、对象存储（OSS）、AI 模型等外部服务配置均为占位符，本地演示推荐/榜单功能不需要。

## 前台 JWT 签名密钥

生产环境启动前需配置独立的 JWT 签名密钥：

```bash
export JWT_SECRET="$(openssl rand -base64 64 | tr -d '\n')"
bin/novel-front.sh start
```

建议生成至少 64 字节的随机密钥，只生成一次并安全保存。`prod` 环境未设置 `JWT_SECRET` 时启动会报错终止；`dev` 环境沿用开发默认配置，请勿用于生产。

## 免责声明

本项目中的爬虫工具仅用于项目初期的测试数据采集，请勿用于商业用途。使用本系统从事任何违法违规行为，后果由使用者自行承担。

## 致谢

感谢原作者 [201206030](https://github.com/201206030) 开源的 novel-plus 项目。
