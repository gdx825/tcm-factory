package com.tcmfactory.core.reader

/**
 * 内置古籍目录。
 *
 * 正文以纯文本随 APK 分发（`assets/books/`），首次启动时导入书架。
 * 收录范围：
 *  · 《伤寒论》张仲景（东汉）
 *  · 《金匮要略》张仲景（东汉）
 *  · 《黄帝内经·素问》
 *  · 《黄帝内经·灵枢》
 *  · 《温病条辨》吴鞠通（清）
 *
 * 正文均已按篇切分、按条文/段落重排，导入后可直接用目录跳转与「读经制卡」。
 * 古籍原文属公有领域；底本为通行整理本，异体字与个别缺字未做校勘，
 * 研读时请以权威校勘本为准。
 */
object SeedBooks {

    data class BuiltinBook(
        val title: String,
        val author: String,
        val dynasty: String,
        /** assets 下的相对路径 */
        val assetPath: String
    )

    val books: List<BuiltinBook> = listOf(
        BuiltinBook(
            title = "伤寒论",
            author = "张仲景",
            dynasty = "东汉",
            assetPath = "books/shanghanlun.txt"
        ),
        BuiltinBook(
            title = "金匮要略",
            author = "张仲景",
            dynasty = "东汉",
            assetPath = "books/jinkuiyaolue.txt"
        ),
        BuiltinBook(
            title = "黄帝内经·素问",
            author = "佚名（旧题黄帝）",
            dynasty = "战国至汉",
            assetPath = "books/huangdi-suwen.txt"
        ),
        BuiltinBook(
            title = "黄帝内经·灵枢",
            author = "佚名（旧题黄帝）",
            dynasty = "战国至汉",
            assetPath = "books/huangdi-lingshu.txt"
        ),
        BuiltinBook(
            title = "温病条辨",
            author = "吴鞠通",
            dynasty = "清",
            assetPath = "books/wenbing-tiaobian.txt"
        )
    )
}
