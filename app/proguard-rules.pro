# Preserve line numbers for crash stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Firebase Firestore — keep data classes used for document mapping
-keep class com.yoki.zarqaproduction.data.model.** { *; }
-keepclassmembers class com.yoki.zarqaproduction.data.model.** { *; }

# Firebase
-keep class com.google.firebase.** { *; }
-keep class com.google.android.gms.** { *; }

# Kotlin coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

# Kotlin metadata
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod

# Lottie
-dontwarn com.airbnb.lottie.**
-keep class com.airbnb.lottie.** { *; }

# Amazon AppStore SDK
-keep class com.amazon.** { *; }
-dontwarn com.amazon.**

# WorkManager (dibawa AdMob) membuat database Room lewat refleksi. Tanpa aturan
# ini R8 membuang konstruktornya dan aplikasi release menutup saat dibuka.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
