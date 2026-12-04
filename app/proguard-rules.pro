# RenderNode is used directly by the canvas renderer.
-keep class android.graphics.RenderNode { *; }
# Document model members are serialised by the .pixelin codec.
-keepclassmembers class com.pixelin.editor.core.document.** { *; }
-dontwarn androidx.compose.**
