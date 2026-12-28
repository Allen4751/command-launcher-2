# Preserve line numbers for readable crash reports
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Preserve annotations and generic signatures required by Moshi & Hilt
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations

# Moshi generated adapters & domain models
-keep @com.squareup.moshi.JsonClass class * { *; }
-keep class **JsonAdapter { *; }
-keepclassmembers class * {
    @com.squareup.moshi.FromJson <methods>;
    @com.squareup.moshi.ToJson <methods>;
}
-keep class com.example.domain.** { *; }

# Suppress benign warnings from optional Kotlin reflection metadata
-dontwarn kotlin.reflect.jvm.internal.**
-dontwarn org.jetbrains.annotations.**

