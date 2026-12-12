APK বানানোর উপায় (কম্পিউটারে কিছু ইনস্টল না করে)

1) github.com এ নতুন একটা repository খুলুন (Private রাখতে পারেন)।
2) এই ফোল্ডারের ভেতরের সব ফাইল (.github ফোল্ডারসহ) repository-তে আপলোড করুন।
3) Actions ট্যাব -> "Build APK" -> কাজ শেষ হলে নিচে Artifacts থেকে
   AndroidFarming-<version>-debug-apk ডাউনলোড করুন। zip খুললে app-debug.apk পাবেন।

Android Studio তে বানাতে চাইলে: এই ফোল্ডারটা Open করে Build > Build APK(s)।

Repository অবশ্যই Private রাখুন: app/debug.keystore এই অ্যাপের সাইন-কী।

বিস্তারিত ও সর্বশেষ ডাউনলোড লিংক: README.md
