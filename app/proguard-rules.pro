# Only strip unused library code; keep everything of ours as written, so crash reports stay readable.
-dontobfuscate
-keep class com.tickit.app.** { *; }
