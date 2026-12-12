# Android Farming

Android অ্যাপ: Facebook অ্যাকাউন্ট ও পেজ, টার্গেট লিংক, ফ্লোটিং উইন্ডো দিয়ে অটো-ফলো, এবং নিজস্ব সার্ভার/SMM API দিয়ে অর্ডার।
An Android app for running Facebook accounts and pages on target links through floating windows, plus own-server and SMM API orders.

## ডাউনলোড / Download
এক ক্লিকে APK ডাউনলোড (বর্তমান ভার্সন 1.10.121):

**[⬇ AndroidFarming-1.10.121.apk ডাউনলোড করুন](https://github.com/maike-l76/androidfarming-build/raw/dist/AndroidFarming-1.10.121.apk)**

- অ্যান্ড্রয়েডে ইনস্টল করার আগে "Unknown sources / অজানা উৎস থেকে ইনস্টল" অনুমতি দিতে হবে।
- নতুন ভার্সনের APK `dist` ব্রাঞ্চে প্রতিবার তৈরি হয়: [dist ব্রাঞ্চ দেখুন](https://github.com/maike-l76/androidfarming-build/tree/dist)।
- কোডে কী বদলেছে: [docs/CHANGELOG.md](docs/CHANGELOG.md)।

## কোড বোঝার জন্য / Where to read first
| ফাইল | কী আছে |
|---|---|
| [docs/HANDOVER.md](docs/HANDOVER.md) | প্রজেক্টের মূল ধারণা, কোডের এলাকাগুলো, চালু থাকা সমস্যা |
| [docs/CHANGELOG.md](docs/CHANGELOG.md) | প্রতিটি ভার্সনে কী বদলেছে |
| [REQUIREMENTS.md](REQUIREMENTS.md) | চালানোর প্রয়োজনীয়তা |
| [README-BUILD.txt](README-BUILD.txt) | GitHub Actions দিয়ে APK বানানোর ধাপ |

## মূল অংশ (`app/src/main/java/app/androidfarming`)
- **ফ্লোটিং উইন্ডো:** `Popups` (স্লট, শুরু/বন্ধ/রিস্টার্ট, কিউ), `PopupService` ও `PopupService1..16` (প্রতি স্লটে একটি উইন্ডো), `FloatPanelService` (কন্ট্রোল প্যানেল), `RunStore` ও `OpenedStore` (রান ও খোলা পেজের হিসাব)।
- **New Order / নিজস্ব সার্ভার:** `SmmPanelView`, `LinksActivity`, `LinkStore`, `WorkPlaceStore`।
- **SMM API:** `SmmStore`, `SmmApi`, `SmmWatch`।
- **সেশন ও লগইন:** `SessionManager` (কুকি সংরক্ষণ ও ফেরত দেওয়া), `Platform`।
- **ব্যাকআপ:** `Backup` (Google Drive-এ এনক্রিপ্টেড)।
- **UI ও সাহায্যকারী:** `MainActivity`, `Ui`, `CardUi`, `BgWork`, `Prefs`।

## কীভাবে বানাবেন / Build
1. এই রিপোজিটরির `main` ব্রাঞ্চে পুশ করলে GitHub Actions-এ "Build APK" চলে।
2. তৈরি APK `dist` ব্রাঞ্চে যায়।
3. বিস্তারিত: [README-BUILD.txt](README-BUILD.txt)।

অ্যান্ড্রয়েড স্টুডিওতে: প্রজেক্ট খুলে Build > Build APK(s)।

## গোপনীয়তা / Security
এই রিপোজিটরিতে ডিবাগ সাইনিং-কী (`app/debug.keystore`) আছে। রিপোজিটরিটি প্রাইভেট রাখুন।
The repository contains a debug signing key. Keep it private.
