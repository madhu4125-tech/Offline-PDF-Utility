# PdfBox-Android: keep only security handlers, resource loader, and font/encoding metadata
# instead of keeping the entire library unshrunk.
-keep class com.tom_roush.pdfbox.android.PDFBoxResourceLoader { *; }
-keep class com.tom_roush.pdfbox.pdmodel.encryption.StandardSecurityHandler { *; }
-keep class com.tom_roush.pdfbox.pdmodel.encryption.PublicKeySecurityHandler { *; }
-keep class com.tom_roush.pdfbox.pdmodel.encryption.SecurityHandler { *; }
-keep class com.tom_roush.pdfbox.pdmodel.encryption.SecurityHandlerFactory { *; }
-keep class com.tom_roush.pdfbox.pdmodel.font.** { *; }
-keep class com.tom_roush.fontbox.cmap.** { *; }
-keep class com.tom_roush.fontbox.afm.** { *; }

# Keep BouncyCastle JCE provider classes instantiated reflectively by name for AES-256 PDF encryption
-keep class org.bouncycastle.jce.provider.BouncyCastleProvider { *; }
-keep class org.bouncycastle.jcajce.provider.symmetric.AES** { *; }
-keep class org.bouncycastle.jcajce.provider.digest.SHA256** { *; }
-keep class org.bouncycastle.jcajce.provider.digest.SHA384** { *; }
-keep class org.bouncycastle.jcajce.provider.digest.SHA512** { *; }
-keep class org.bouncycastle.jcajce.provider.digest.MD5** { *; }
-keep class org.bouncycastle.jcajce.provider.util.** { *; }
-keepclassmembers class * extends java.security.Provider { *; }

# Suppress warnings for optional desktop JVM / unused references
-dontwarn com.tom_roush.pdfbox.**
-dontwarn com.tom_roush.fontbox.**
-dontwarn org.bouncycastle.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**
-dontwarn javax.naming.**
