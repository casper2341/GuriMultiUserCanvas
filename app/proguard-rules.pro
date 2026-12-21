# R8 rules for the app's release build (isMinifyEnabled = true). The libraries bring their own
# rules (Firebase, Compose, Hilt...), and each module's consumer-rules.pro adds its own: the
# Firebase model classes are kept in core/model/consumer-rules.pro.

# Keep file names and line numbers so crash reports point at real code. The app bundle carries
# R8's mapping.txt inside it, so Play Console turns the shortened names back into the originals.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
