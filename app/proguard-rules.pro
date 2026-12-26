# Preserve line numbers for readable crash reports
-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,AnnotationDefault
-renamesourcefileattribute SourceFile

# Preserve WebView JavaScript bridge methods
-keepclassmembers class com.doctorlestrange.store.ui.screens.WebAppNativeBridge {
    @android.webkit.JavascriptInterface <methods>;
}

# Preserve Retrofit service interface
-keep,allowobfuscation,allowshrinking interface com.doctorlestrange.store.data.remote.GitHubApiService { *; }

# Preserve Moshi codegen adapters & DTO classes
-keepclassmembers class com.doctorlestrange.store.data.remote.** { *; }
-keep class com.doctorlestrange.store.data.remote.**JsonAdapter { *; }

# Preserve Room entities & DAOs
-keep class com.doctorlestrange.store.data.local.** { *; }

# Silence benign optional warnings from OkHttp/Retrofit transitive metadata
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**
