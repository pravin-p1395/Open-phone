# MyPhoneUse

एक Android ऐप जिसमें AI मॉडल accessibility service से आपका फोन चलाता है (PC, ADB या root नहीं चाहिए).
यह MIT-licensed प्रोजेक्ट OpenPhoneUse (© 2026 joungminsung) पर आधारित है. LICENSE फाइल हटाना मत.

## APK बनाने के steps
1. GitHub पर नई repo बनाओ और इस ZIP की सारी फाइलें upload/push करो.
2. Actions टैब → "Build APK" → Run workflow.
3. 10-20 मिनट बाद वही run खोलो, नीचे Artifacts में MyPhoneUse-apk डाउनलोड करो (ZIP में APK है).
4. फोन में install करो (Android 11+). फिर Settings → Accessibility में ऐप चालू करो.

## नाम / package बदलना
- Package ID: app/build.gradle.kts → applicationId
- ऐप का नाम: app/src/main/res/values/strings.xml → app_name
- Icon: app/src/main/res/mipmap-anydpi-v26 और drawable फोल्डर

## अपनी permanent signing key (optional, updates के लिए)
keytool -genkeypair -v -keystore my.jks -alias myphoneuse -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 my.jks   ← इसे GitHub Secret RELEASE_KEYSTORE_BASE64 में डालो
साथ में secrets: RELEASE_STORE_PASSWORD, RELEASE_KEY_ALIAS, RELEASE_KEY_PASSWORD

## नए फीचर (इस वर्शन में जोड़े)
- **API + Test बटन:** Settings में provider चुनो (OpenAI, Claude, Grok, Gemini, या "Other" में OpenRouter/Groq/कोई भी),
  API key डालो और उसके नीचे **Test** दबाओ। असली टेस्ट मैसेज जाता है; सही हो तो ✅ और model का नाम, गलत हो तो ❌ और वजह।
  ध्यान रखो: मॉडल में tool-calling होनी चाहिए, वरना फोन चलाने वाला agent काम नहीं करेगा।
- **"Hey नाम" वेक वर्ड:** Settings → Display and voice → "Hey assistant (wake word)" चालू करो, माइक की अनुमति दो,
  और नाम बदलना हो तो "Assistant name" में डालकर Save करो (डिफ़ॉल्ट: Praveen; हिंदी या English किसी भी spelling में पहचानेगा).
  बोलो: "हे प्रवीण, यूट्यूब खोलो" (एक साँस में), या सिर्फ़ "हे प्रवीण" → बीप → फिर काम बोलो।
- **हिंदी:** आवाज़ की भाषा डिफ़ॉल्ट हिंदी (hi-IN) है, और मॉडल को हिंदी/Hinglish समझने का निर्देश दिया गया है।

## वेक वर्ड की सीमाएँ (ईमानदारी से)
- बैकग्राउंड में लगातार माइक चलता है: बैटरी खर्च होती है और नोटिफिकेशन दिखता है।
- कई फोन में Google की आवाज़-पहचान हर बार हल्की बीप करती है। ऑफ़लाइन हिंदी पैक हो तो शांत रहता है।
- ऐप खुला हो या कोई टास्क चल रहा हो तब वेक वर्ड रुका रहता है।
- फोन रीस्टार्ट के बाद ऐप एक बार खोलना पड़ेगा (Android 14+ का नियम)।
- नाम ऐसा रखो जो रोज़मर्रा की बातचीत में न आता हो, वरना गलती से चालू हो सकता है।
