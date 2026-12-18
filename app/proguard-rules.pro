# kotlinx-serialization: keep the generated serializers of our @Serializable DTOs
# (they are looked up by name at run time). Room, the manifest components and
# Compose ship their own consumer rules or are kept through the manifest.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class app.dailylife.**$$serializer { *; }
-keepclassmembers @kotlinx.serialization.Serializable class app.dailylife.** {
    *** Companion;
    *** INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class app.dailylife.**
-keepclassmembers class app.dailylife.<1> {
    static <1>$Companion Companion;
}
