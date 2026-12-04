# apksig (signs the "Sagasu names" helper app) reads and writes ASN.1 structures through
# reflection on annotated fields.
-keep class com.android.apksig.internal.asn1.** { *; }
-keep @com.android.apksig.internal.asn1.Asn1Class class * { *; }
