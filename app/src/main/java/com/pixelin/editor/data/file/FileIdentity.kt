package com.pixelin.editor.data.file

/** Opaque storage key; the wrapper type keeps ids out of name parameters. */
@JvmInline
value class FileId(val value: String) {
    override fun toString(): String = value
}

/** User-facing label; never used as a path or storage key. */
@JvmInline
value class DisplayName(val value: String) {
    override fun toString(): String = value
}
