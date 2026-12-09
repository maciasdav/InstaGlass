# The module is entered through reflection: LSPosed instantiates Entry from
# xposed_init, and Settings writes GlassParams fields by reference. Keep it whole.
-keep class io.github.maciasdav.instaglass.** { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# LSPosed provides the Xposed API at runtime (compileOnly).
-dontwarn de.robv.android.xposed.**
