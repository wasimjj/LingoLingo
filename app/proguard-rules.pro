# No reflection-based serialization is used; default rules are sufficient.
# Google sign-in: the Play services provider is found by name.
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }
