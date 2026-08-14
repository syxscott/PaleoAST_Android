# PaleoAST Android ProGuard / R8 规则
# 适用于 release 构建 (Phase 5)

# ===== Chaquopy (Python SDK) =====
-keep class com.chaquo.python.** { *; }
-keep class org.chaquo.python.** { *; }
-keepattributes *Annotation*
-keepclassmembers class * {
    @com.chaquo.python.* <fields>;
    @com.chaquo.python.* <methods>;
}
-dontwarn com.chaquo.python.**

# ===== Python 算法层 (dataclass + dataclass fields 反射) =====
-keep class paleoast.** { *; }
-keep class paleoast.paleoast_api.** { *; }
-keepclassmembers class paleoast.** { *; }
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keepattributes Exceptions, *Annotation*

# Python dataclass / NamedTuple 需要构造 + __dataclass_fields__ 反射
-keepclassmembers class paleoast.** {
    <init>(...);
    *** __dataclass_fields__;
    *** __dict__;
}
-keep class paleoast.**$* { *; }   # 内部类 (如 EFAResult 嵌套 EFAHarmonic)

# ===== Python 3.10 stdlib embedded =====
-keep class org.python.** { *; }
-dontwarn org.python.**
-dontwarn org.python.core.**

# Bio / Biopython (可选, 缺失时不影响)
-dontwarn org.biojava.**
-dontwarn Bio.**

# ===== Kotlinx Serialization =====
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keep,includedescriptorclasses class **$$serializer { *; }
-keepclassmembers class * {
    *** Companion;
}
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}

# ===== Kotlinx Coroutines =====
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }
-dontwarn kotlinx.coroutines.**

# ===== Compose =====
-keep class androidx.compose.runtime.** { *; }
-keep class androidx.compose.ui.tooling.** { *; }
-keep class androidx.compose.ui.graphics.layer.** { *; }   # GraphicsLayer
-dontwarn androidx.compose.**

# ===== Material 3 =====
-keep class com.google.android.material.** { *; }
-dontwarn com.google.android.material.**

# ===== App classes =====
-keep class com.paleoast.android.** { *; }
-keepclassmembers class com.paleoast.android.bridge.** { *; }
-keepclassmembers class com.paleoast.android.data.** { *; }
-keep class com.paleoast.android.data.ExportRepository { *; }
-keep class com.paleoast.android.data.AnalysisRepository { *; }

# Chaquopy 反射用的方法
-keepclassmembers class com.paleoast.android.bridge.PaleoPython {
    public static *** getInstance(...);
    public static *** getModule(...);
    public static *** getVersion();
    public static *** init();
}

# ===== DataStore =====
-keep class androidx.datastore.** { *; }
-keep class androidx.datastore.preferences.** { *; }
-keepclassmembers class * extends androidx.datastore.preferences.core.PreferenceDataStoreFactory { *; }

# ===== FileProvider (导出文件分享) =====
-keep class androidx.core.content.FileProvider { *; }
-keep class * extends androidx.core.content.FileProvider { *; }

# ===== 防止误删 =====
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# 保留 enum values
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# 保留 Parcelable
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}

# ===== Kotlin metadata (反射安全) =====
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keep class kotlin.Metadata { *; }
-dontwarn kotlin.**

# ===== 防止 conscrypt / okhttp 警告 (Chaquopy 间接依赖) =====
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**

# ===== AndroidX core (Compose 间接) =====
-dontwarn androidx.**

