#!/usr/bin/env python3
"""Writes the setup screen's texts, in English and in translation, as app/src/main/res/values*/tinykey_setup.xml.

These are TinyKey's own strings, kept apart from HeliBoard's strings.xml files (which its translators maintain).
The translations were written without review by native speakers; corrections are welcome. In every language the
first %s is the app's name. Run this after changing a text below.
"""
from pathlib import Path
from xml.sax.saxutils import escape

KEYS = ["welcome_headline", "welcome_subtitle", "welcome_tag_offline", "welcome_tag_private", "welcome_tag_languages",
        "welcome_enable_instruction", "welcome_switch_instruction", "welcome_try_title", "welcome_try_instruction",
        "welcome_try_placeholder"]

# Android resource folder suffix ("" is the default, English) -> the texts, in the order of KEYS.
TEXTS = {
    "": ["Just say it.",
         "TinyKey turns your voice into text right on your phone. What you say never leaves the phone, and it works without internet.",
         "Offline", "Private", "94 languages",
         "Turn on %s in your phone's keyboard list. Android shows the same warning for every keyboard you add.",
         "Choose %s as the keyboard you type with.",
         "Try voice typing",
         "You're all set. Tap the box, then tap the mic above the keys and speak.",
         "Tap here and start talking"],
    "hi": ["बस बोल दीजिए।",
           "TinyKey आपकी आवाज़ को आपके फ़ोन पर ही टेक्स्ट में बदलता है। आप जो बोलते हैं वह फ़ोन से बाहर नहीं जाता, और यह बिना इंटरनेट के चलता है।",
           "ऑफ़लाइन", "निजी", "94 भाषाएँ",
           "अपने फ़ोन की कीबोर्ड सूची में %s चालू करें। Android हर नए कीबोर्ड के लिए यही चेतावनी दिखाता है।",
           "टाइप करने के लिए %s को अपना कीबोर्ड चुनें।",
           "बोलकर टाइप करके देखें",
           "सब तैयार है। बॉक्स पर टैप करें, फिर कीबोर्ड के ऊपर माइक दबाएँ और बोलें।",
           "यहाँ टैप करें और बोलना शुरू करें"],
    "mr": ["फक्त बोला.",
           "TinyKey तुमचा आवाज तुमच्या फोनवरच मजकुरात बदलतो. तुम्ही जे बोलता ते फोनच्या बाहेर जात नाही, आणि हे इंटरनेटशिवाय चालते.",
           "ऑफलाइन", "खाजगी", "94 भाषा",
           "तुमच्या फोनच्या कीबोर्ड सूचीमध्ये %s चालू करा. Android प्रत्येक नवीन कीबोर्डसाठी हीच सूचना दाखवतो.",
           "टाइप करण्यासाठी %s हा तुमचा कीबोर्ड म्हणून निवडा.",
           "बोलून टाइप करून पहा",
           "सर्व तयार आहे. बॉक्सवर टॅप करा, मग कीबोर्डच्या वरचा माइक दाबा आणि बोला.",
           "इथे टॅप करा आणि बोलायला सुरुवात करा"],
    "bn": ["শুধু বলুন।",
           "TinyKey আপনার কণ্ঠকে আপনার ফোনেই লেখায় পরিণত করে। আপনি যা বলেন তা ফোনের বাইরে যায় না, আর এটি ইন্টারনেট ছাড়াই কাজ করে।",
           "অফলাইন", "ব্যক্তিগত", "৯৪টি ভাষা",
           "আপনার ফোনের কিবোর্ড তালিকায় %s চালু করুন। Android প্রতিটি নতুন কিবোর্ডের জন্য একই সতর্কবার্তা দেখায়।",
           "টাইপ করার জন্য %s-কে আপনার কিবোর্ড হিসেবে বেছে নিন।",
           "বলে টাইপ করে দেখুন",
           "সব প্রস্তুত। বক্সে ট্যাপ করুন, তারপর কিবোর্ডের উপরের মাইকে ট্যাপ করে বলুন।",
           "এখানে ট্যাপ করে বলা শুরু করুন"],
    "ur": ["بس بول دیجیے۔",
           "TinyKey آپ کی آواز کو آپ کے فون پر ہی متن میں بدلتا ہے۔ آپ جو بولتے ہیں وہ فون سے باہر نہیں جاتا، اور یہ انٹرنیٹ کے بغیر چلتا ہے۔",
           "آف لائن", "نجی", "94 زبانیں",
           "اپنے فون کی کی بورڈ فہرست میں %s آن کریں۔ Android ہر نئے کی بورڈ کے لیے یہی انتباہ دکھاتا ہے۔",
           "ٹائپ کرنے کے لیے %s کو اپنا کی بورڈ منتخب کریں۔",
           "بول کر ٹائپ کر کے دیکھیں",
           "سب تیار ہے۔ خانے پر ٹیپ کریں، پھر کی بورڈ کے اوپر مائیک دبائیں اور بولیں۔",
           "یہاں ٹیپ کریں اور بولنا شروع کریں"],
    "es": ["Solo dilo.",
           "TinyKey convierte tu voz en texto en tu propio teléfono. Lo que dices nunca sale del teléfono, y funciona sin internet.",
           "Sin conexión", "Privado", "94 idiomas",
           "Activa %s en la lista de teclados de tu teléfono. Android muestra el mismo aviso con cada teclado que añades.",
           "Elige %s como el teclado con el que escribes.",
           "Prueba el dictado por voz",
           "Todo listo. Toca el cuadro, luego toca el micrófono sobre las teclas y habla.",
           "Toca aquí y empieza a hablar"],
    "fr": ["Dites-le, tout simplement.",
           "TinyKey transforme votre voix en texte directement sur votre téléphone. Ce que vous dites ne quitte jamais le téléphone, et cela fonctionne sans internet.",
           "Hors ligne", "Privé", "94 langues",
           "Activez %s dans la liste des claviers de votre téléphone. Android affiche le même avertissement pour chaque clavier ajouté.",
           "Choisissez %s comme clavier de saisie.",
           "Essayez la saisie vocale",
           "Tout est prêt. Touchez la zone de texte, puis le micro au-dessus des touches, et parlez.",
           "Touchez ici et commencez à parler"],
    "de": ["Sag es einfach.",
           "TinyKey verwandelt deine Stimme direkt auf deinem Telefon in Text. Was du sagst, verlässt das Telefon nie, und es funktioniert ohne Internet.",
           "Offline", "Privat", "94 Sprachen",
           "Schalte %s in der Tastaturliste deines Telefons ein. Android zeigt bei jeder neuen Tastatur dieselbe Warnung.",
           "Wähle %s als die Tastatur, mit der du schreibst.",
           "Spracheingabe ausprobieren",
           "Alles bereit. Tippe auf das Feld, dann auf das Mikrofon über den Tasten, und sprich.",
           "Hier tippen und lossprechen"],
    "pt": ["É só falar.",
           "O TinyKey transforma a sua voz em texto no próprio telefone. O que você diz nunca sai do telefone, e funciona sem internet.",
           "Offline", "Privado", "94 idiomas",
           "Ative o %s na lista de teclados do seu telefone. O Android mostra o mesmo aviso para cada teclado adicionado.",
           "Escolha o %s como o teclado para digitar.",
           "Experimente a digitação por voz",
           "Tudo pronto. Toque na caixa, depois no microfone acima das teclas, e fale.",
           "Toque aqui e comece a falar"],
    "ru": ["Просто скажите.",
           "TinyKey превращает ваш голос в текст прямо на телефоне. То, что вы говорите, не покидает телефон, и всё работает без интернета.",
           "Без сети", "Приватно", "94 языка",
           "Включите %s в списке клавиатур телефона. Android показывает одно и то же предупреждение для каждой новой клавиатуры.",
           "Выберите %s как клавиатуру для набора.",
           "Попробуйте голосовой ввод",
           "Всё готово. Нажмите на поле, затем на микрофон над клавишами и говорите.",
           "Нажмите здесь и начните говорить"],
    "uk": ["Просто скажіть.",
           "TinyKey перетворює ваш голос на текст просто на телефоні. Те, що ви кажете, не залишає телефон, і все працює без інтернету.",
           "Без мережі", "Приватно", "94 мови",
           "Увімкніть %s у списку клавіатур телефона. Android показує те саме попередження для кожної нової клавіатури.",
           "Виберіть %s як клавіатуру для набору.",
           "Спробуйте голосовий набір",
           "Усе готово. Торкніться поля, потім мікрофона над клавішами й говоріть.",
           "Торкніться тут і почніть говорити"],
    "ar": ["فقط قلها.",
           "يحوّل TinyKey صوتك إلى نص على هاتفك مباشرة. ما تقوله لا يغادر الهاتف أبدًا، ويعمل بدون إنترنت.",
           "بلا اتصال", "خاص", "94 لغة",
           "فعّل %s في قائمة لوحات المفاتيح على هاتفك. يعرض Android التحذير نفسه مع كل لوحة مفاتيح تضيفها.",
           "اختر %s لوحة المفاتيح التي تكتب بها.",
           "جرّب الكتابة بالصوت",
           "كل شيء جاهز. انقر على المربع، ثم انقر على الميكروفون فوق المفاتيح وتحدث.",
           "انقر هنا وابدأ بالتحدث"],
    "in": ["Ucapkan saja.",
           "TinyKey mengubah suara Anda menjadi teks langsung di ponsel. Apa yang Anda ucapkan tidak pernah keluar dari ponsel, dan berfungsi tanpa internet.",
           "Offline", "Pribadi", "94 bahasa",
           "Aktifkan %s di daftar keyboard ponsel Anda. Android menampilkan peringatan yang sama untuk setiap keyboard yang ditambahkan.",
           "Pilih %s sebagai keyboard untuk mengetik.",
           "Coba mengetik dengan suara",
           "Semua siap. Ketuk kotaknya, lalu ketuk mikrofon di atas tombol dan bicaralah.",
           "Ketuk di sini dan mulai bicara"],
    "tr": ["Sadece söyle.",
           "TinyKey sesini doğrudan telefonunda metne dönüştürür. Söylediklerin telefondan asla çıkmaz ve internet olmadan çalışır.",
           "Çevrimdışı", "Gizli", "94 dil",
           "Telefonunun klavye listesinde %s klavyesini aç. Android eklediğin her klavye için aynı uyarıyı gösterir.",
           "Yazarken kullanacağın klavye olarak %s klavyesini seç.",
           "Sesle yazmayı dene",
           "Her şey hazır. Kutuya dokun, sonra tuşların üstündeki mikrofona dokun ve konuş.",
           "Buraya dokun ve konuşmaya başla"],
    "ja": ["話すだけ。",
           "TinyKey は、あなたの声をスマートフォン上でそのまま文字に変換します。話した内容が端末の外に出ることはなく、インターネットなしで動作します。",
           "オフライン", "プライベート", "94 言語",
           "スマートフォンのキーボード一覧で %s をオンにしてください。Android は、追加するすべてのキーボードに同じ警告を表示します。",
           "入力に使うキーボードとして %s を選択してください。",
           "音声入力を試す",
           "準備ができました。ボックスをタップし、キーの上のマイクをタップして話してください。",
           "ここをタップして話し始めてください"],
    "ko": ["그냥 말하세요.",
           "TinyKey는 목소리를 휴대전화에서 바로 글자로 바꿉니다. 말한 내용은 휴대전화 밖으로 나가지 않으며, 인터넷 없이도 작동합니다.",
           "오프라인", "비공개", "94개 언어",
           "휴대전화의 키보드 목록에서 %s을(를) 켜세요. Android는 추가하는 모든 키보드에 같은 경고를 표시합니다.",
           "입력할 때 사용할 키보드로 %s을(를) 선택하세요.",
           "음성 입력 사용해 보기",
           "준비가 끝났습니다. 상자를 탭한 다음 키 위의 마이크를 탭하고 말하세요.",
           "여기를 탭하고 말하기 시작하세요"],
    "zh-rCN": ["说出来就行。",
               "TinyKey 直接在你的手机上把语音转成文字。你说的话不会离开手机，没有网络也能使用。",
               "离线", "私密", "94 种语言",
               "在手机的键盘列表中开启 %s。Android 对每个新添加的键盘都会显示同样的警告。",
               "选择 %s 作为你的输入键盘。",
               "试试语音输入",
               "一切就绪。点按输入框，再点按按键上方的麦克风，然后开始说话。",
               "点按这里开始说话"],
}


def android_text(text):
    """A string as an Android resource: XML-escaped, with apostrophes and quotes escaped for aapt."""
    return escape(text).replace("'", "\\'").replace('"', '\\"')


def main():
    res = Path(__file__).resolve().parents[2] / "app/src/main/res"
    for folder, texts in TEXTS.items():
        assert len(texts) == len(KEYS), folder
        lines = ['<?xml version="1.0" encoding="utf-8"?>',
                 "<!-- TinyKey's setup screen. Generated by tools/translations/setup_screen.py: edit the texts there. -->",
                 "<resources>"]
        lines += [f'    <string name="{key}">{android_text(text)}</string>' for key, text in zip(KEYS, texts)]
        lines.append("</resources>")
        target = res / ("values" + ("-" + folder if folder else "")) / "tinykey_setup.xml"
        target.parent.mkdir(exist_ok=True)
        target.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"{len(TEXTS)} languages written")


if __name__ == "__main__":
    main()
