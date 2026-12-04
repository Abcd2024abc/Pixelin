package com.pixelin.editor.core

/** Half-open pixel rectangle: left/top inclusive, right/bottom exclusive. */
data class IntRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val isEmpty: Boolean get() = right <= left || bottom <= top

    /** Fits all four edges inside a w-by-h canvas; the result may be empty. */
    fun clampTo(w: Int, h: Int): IntRect = IntRect(
        left.coerceIn(0, w),
        top.coerceIn(0, h),
        right.coerceIn(0, w),
        bottom.coerceIn(0, h),
    )

    fun union(other: IntRect): IntRect {
        if (other.isEmpty) return this
        if (isEmpty) return other
        return IntRect(
            minOf(left, other.left),
            minOf(top, other.top),
            maxOf(right, other.right),
            maxOf(bottom, other.bottom),
        )
    }

    fun intersects(other: IntRect): Boolean =
        !isEmpty && !other.isEmpty &&
            left < other.right && other.left < right &&
            top < other.bottom && other.top < bottom

    companion object {
        val EMPTY = IntRect(0, 0, 0, 0)

        /** Square rect of side 2*radius+1 centred on the given pixel. */
        fun around(x: Int, y: Int, radius: Int): IntRect =
            IntRect(x - radius, y - radius, x + radius + 1, y + radius + 1)
    }
}
