# Readable stack traces in release builds.
-keepattributes SourceFile,LineNumberTable

# Gson rules: https://github.com/google/gson/blob/master/examples/android-proguard-example/proguard.cfg

# Gson uses generic type information stored in a class file when working with fields. Proguard
# removes such information by default, so configure it to keep all of it.
-keepattributes Signature

# Gson specific classes
-dontwarn sun.misc.**

# Application classes that will be serialized/deserialized with Gson.
-keep class com.nordinary.hush.models.** { <fields>; }
-keep class com.nordinary.hush.packs.PackSource { <fields>; <init>(...); }
-keep class com.nordinary.hush.packs.PackCatalog$* { <fields>; <init>(...); }
-keep class com.nordinary.hush.packs.PackManifest$* { <fields>; <init>(...); }
-keep class com.nordinary.hush.online.FreesoundProvider$* { <fields>; <init>(...); }

# Prevent proguard from stripping interface information from TypeAdapter, TypeAdapterFactory,
# JsonSerializer, JsonDeserializer instances (so they can be used in @JsonAdapter)
-keep class * extends com.google.gson.TypeAdapter
-keep class * implements com.google.gson.TypeAdapterFactory
-keep class * implements com.google.gson.JsonSerializer
-keep class * implements com.google.gson.JsonDeserializer

# Prevent R8 from leaving Data object members always null
-keepclassmembers,allowobfuscation class * {
  @com.google.gson.annotations.SerializedName <fields>;
}

# Retain generic signatures of TypeToken and its subclasses with R8 version 3.0 and higher.
-keep,allowobfuscation,allowshrinking class com.google.gson.reflect.TypeToken
-keep,allowobfuscation,allowshrinking class * extends com.google.gson.reflect.TypeToken

# keep parcelable and serializable classes
-keepnames class * extends android.os.Parcelable
-keepnames class * extends java.io.Serializable
