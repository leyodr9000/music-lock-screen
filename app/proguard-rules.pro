# R8 for a module that is loaded by somebody else.
#
# Nothing outside this file reaches our code the normal way: LSPosed reads the class name out of
# META-INF/xposed/java_init.list and instantiates it reflectively, so from R8's point of view the whole module
# is unreachable and would otherwise be stripped down to nothing.

# The Xposed API is compileOnly - it exists in the host process at runtime and is deliberately
# not packaged, so R8 sees dangling references to it.
-dontwarn io.github.libxposed.**
-keep class io.github.libxposed.api.** { *; }

# The SuperLyric API ships consumer rules for the @Wire fields and the AIDL stubs, but not for
# the hidden android.os.ServiceManager it looks the service up through - not on the compile
# classpath, present at runtime inside SystemUI, so the dangling reference is expected.
-dontwarn android.os.ServiceManager
#
# The rest of it is kept whole because two paths are reflective and would only fail in release:
# WireCodec builds every struct with getDeclaredConstructor().newInstance(), which no keep rule
# covers, and the legacy 3.x transport reads SuperLyricData back off a Parcel by class name. Both
# degrade quietly - the first throws WireFormatException on every frame, the second finds nothing.
-keep class com.hchen.superlyricapi.** { *; }

-keepattributes Signature, *Annotation*


-repackageclasses
-keep class com.os4.musiccover.pixel.PixelEntry { *; }
