# FreeLLM Android ProGuard Rules

# Keep Hilt generated classes
-keep class dagger.hilt.** { *; }
-keep class com.freellm.android.**Hilt*.java { *; }

# Keep Room entities and DAOs
-keep class com.freellm.android.data.db.** { *; }

# Keep Ktor serialization
-keep class kotlinx.serialization.** { *; }
-keep class io.ktor.serialization.** { *; }

# Keep OkHttp
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }
-dontwarn okhttp3.**

# Keep Kotlinx Coroutines
-keep class kotlinx.coroutines.** { *; }

# Keep Kotlinx Datetime
-keep class kotlinx.datetime.** { *; }

# Keep Coil
-keep class coil3.** { *; }

# Keep Material3
-keep class androidx.compose.material3.** { *; }

# Keep Navigation
-keep class androidx.navigation.** { *; }

# Keep DataStore
-keep class androidx.datastore.** { *; }

# Keep Security Crypto
-keep class androidx.security.crypto.** { *; }

# Keep Ktor
-keep class io.ktor.** { *; }
-dontwarn io.ktor.**

# Keep application classes
-keep class com.freellm.android.** { *; }

# Keep serialization for data classes
-keepclassmembers class * {
    @kotlinx.serialization.Serializable *;
}

# Prevent obfuscation of enum values
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}