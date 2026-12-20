# Keep Firebase RTDB / Parcelable model classes intact for reflection serialization
-keep class com.RightDirection.ShoppingList.models.** { *; }
-keepclassmembers class com.RightDirection.ShoppingList.models.** { *; }

# Keep custom views, preferences, and fragments inflated from XML
-keep class com.RightDirection.ShoppingList.views.** { *; }
-keep class com.RightDirection.ShoppingList.fragments.** { *; }

# Keep third-party UI & SQLite helper classes
-keep class com.readystatesoftware.sqliteasset.** { *; }
-keep class com.jjoe64.graphview.** { *; }
-keep class com.github.chrisbanes.photoview.** { *; }
-keep class de.hdodenhof.circleimageview.** { *; }

# Firebase & FirebaseUI
-keepattributes Signature
-keepattributes *Annotation*
-keepclassmembers class * {
    @com.google.firebase.database.PropertyName *;
    @com.google.firebase.database.Exclude *;
}

# Parcelable
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}

# Ignore benign warnings from older libraries
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
