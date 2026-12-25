# WorkManager creates its database by name, so shrinking must leave the constructor in.
# Without this the release version crashes as soon as it opens.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
