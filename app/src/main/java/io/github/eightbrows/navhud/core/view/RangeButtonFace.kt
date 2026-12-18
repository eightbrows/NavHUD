package io.github.eightbrows.navhud.core.view

/**
 * 縮尺のボタン（右の操作列の真ん中、§6.1）の中身。text はボタンに出す文字、filled は塗りつぶす（反転）か。
 * - AUTO: R1 の距離だけ（例「500m」）を塗りつぶしで
 * - 手動: R1 の距離だけを枠だけで
 * - PAN 中: 黄色で「PAN」と距離の2行（§6.10。塗らない）
 * mark はボタンの右上の小さな印（20261218-D01）: 自動縮尺の広域の上限を広域側にしている間の「▲」。2 段からは段数を添える（「▲2」）。なければ null。
 * PAN 中は自動縮尺が止まっているので出さない（20261218-D02。段数は NavState にそのまま残り、PAN が終わったら、そのときの段数で出す）
 */
data class RangeButtonFace(val text: String, val filled: Boolean, val pan: Boolean, val mark: String? = null) {
    companion object {
        fun of(rangeM: Double, auto: Boolean, pan: Boolean, widenedSteps: Int = 0): RangeButtonFace {
            val r1 = HudFormat.rangeLabel(rangeM)
            return if (pan) RangeButtonFace("PAN\n$r1", filled = false, pan = true) else RangeButtonFace(r1, filled = auto, pan = false, widenMark(widenedSteps))
        }

        /** 広域側にしている段数の印（0 はなし） */
        fun widenMark(steps: Int): String? = when {
            steps <= 0 -> null
            steps == 1 -> "▲"
            else -> "▲$steps"
        }
    }
}
