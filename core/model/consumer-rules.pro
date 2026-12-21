# Rules this module adds to the app's R8 shrinking (the release build).
#
# Firebase builds and saves these classes by reflection: Firestore's toObject()/set() and the
# Realtime Database's getValue()/setValue() need each model's no-argument constructor, fields,
# getters and setters under their original names (they are the keys in the database), its enums'
# constant names, and the generic types of its List and Map properties. Without this rule a
# shrunk build reads every room, stroke and game back as empty defaults, or crashes.
-keepattributes Signature,*Annotation*,InnerClasses,EnclosingMethod
-keep class com.guri.core.model.** { *; }
