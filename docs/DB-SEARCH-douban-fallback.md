# DB-SEARCH · 豆瓣搜索兜底与双语标题（2026-12-30）

## 一手资料和选择

| 路径 | 来源及用途 | 结论 |
| --- | --- | --- |
| 保持原状 | [SJTU-Autoseed](<https://github.com/Rhilip/SJTU-Autoseed/blob/master/run.py>) 用 `movie.douban.com/j/subject_suggest?q=` 按名称联想。 | 小响应，保留为首选；不能假设中英拼接一定命中。 |
| 直接采用其他项目实现 | [Jellyfin MetaShark](<https://github.com/cxfksword/jellyfin-plugin-metashark/blob/main/Jellyfin.Plugin.MetaShark/Api/DoubanApi.cs#L255-L330>) 按 `www.douban.com/search?cat=1002&q=` 搜索并区分电影和剧集，另有[建议卡片](<https://github.com/cxfksword/jellyfin-plugin-metashark/blob/main/Jellyfin.Plugin.MetaShark/Api/DoubanApi.cs#L431-L500>) `/j/search_suggest`。[Obsidian Douban](<https://github.com/Wanxp/obsidian-douban/blob/9009c813a53ab184100fc451588b2a8e64e381c6/src/org/wanxp/douban/data/search/searcher/MoviePageSearchPageFetcher.ts#L4-L10>) 用 `www.douban.com/j/search?q=&start=&cat=1002`。 | 前者涉及重新解析网页，后者本次匿名检索返回 HTTP 403，不照搬。 |
| WebHTV 适配（选用） | 复用 [PersonalRecommendationService](../app/src/main/java/com/fongmi/android/tv/service/PersonalRecommendationService.java) 已有的 `search.douban.com/movie/subject_search?search_text=&cat=1002`、`window.__DATA__` 提取、串行调度、缓存和冷却。 | 只在建议接口明确空数组时补查一次。无新凭据、依赖或站点；不解析执行脚本。 |

## 实测与验收

- [中英混合片名](<https://search.douban.com/movie/subject_search?search_text=%E5%85%8B%E9%87%8C%E5%A4%AB%C2%B7%E5%B8%83%E6%96%AF%E7%9A%84%E6%83%8A%E9%99%A9%E5%86%8D%E5%86%92%E9%99%A9%20The%20Further%20Mis-Adventures%20of%20Cliff%20Booth&cat=1002>)：建议 0 条，网页返回 37296243，标题含方向控制符和 `(2026)`。同一影片的中文名和英文原名分别可在建议接口找到。
- [牧神记](<https://search.douban.com/movie/subject_search?search_text=%E7%89%A7%E7%A5%9E%E8%AE%B0&cat=1002>)：网页 4 条，包括 2024–2026 的年番 1–3；保留分季信息，不将相似度排序当成自动绑定。以上是匿名抽样，非端点可用性承诺。
- 仅涉及详情资料的手动搜索与自动匹配；评论和人物保持严格入口。拒绝空缓存，取消、错误、限流不额外联网；保留原有年份、类型与唯一性门槛，不凭片名的一部分选择。
- 回退：撤销本次 DB-SEARCH 提交；不涉及迁移，不影响此前 DB-SUGGEST-EMPTY 空缓存修复。
