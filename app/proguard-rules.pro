# The helper is started by app_process from a shell, so R8 can't see it's used.
-keep class com.usman.datamanager.helper.** { *; }
-keepattributes *Annotation*
