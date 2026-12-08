import os
import re

# 1. Update all strings.xml files
translations = {
    "values": ("محلل شبكة الذكاء الاصطناعي", "تحليل فوري بالذكاء الاصطناعي لأداء الشبكة، جودة الإشارة والتوصيات"),
    "values-ar": ("محلل شبكة الذكاء الاصطناعي", "تحليل فوري بالذكاء الاصطناعي لأداء الشبكة، جودة الإشارة والتوصيات"),
    "values-en": ("AI Network Analyst", "Instant AI analysis of network performance, signal quality, and recommendations"),
    "values-ru": ("ИИ-аналитик сети", "Мгновенный анализ производительности сети, качества сигнала и рекомендации"),
    "values-zh": ("AI 网络分析师", "对网络性能、信号质量和优化建议进行即时 AI 分析"),
    "values-es": ("Analista de red IA", "Análisis instantáneo con IA del rendimiento de red, calidad de señal y recomendaciones"),
    "values-tr": ("Yapay Zeka Ağ Analisti", "Ağ performansı, sinyal kalitesi ve akıllı öneriler için anlık yapay zeka analizi"),
    "values-fr": ("Analyste réseau IA", "Analyse IA instantanée des performances réseau, de la qualité du signal et recommandations"),
    "values-hi": ("AI नेटवर्क विश्लेषक", "नेटवर्क प्रदर्शन, सिग्नल गुणवत्ता और स्मार्ट सुझावों का त्वरित AI विश्लेषण")
}

for root, dirs, files in os.walk("app/src/main/res"):
    for file in files:
        if file == "strings.xml":
            path = os.path.join(root, file)
            with open(path, "r", encoding="utf-8") as f:
                content = f.read()
            
            # Update app_name to CellZing
            content = re.sub(r'<string name="app_name">[^<]+</string>', '<string name="app_name">CellZing</string>', content)
            
            # Check directory name
            dir_name = os.path.basename(root)
            if dir_name in translations:
                title, subtitle = translations[dir_name]
                if "ai_analyst_title" not in content:
                    # insert before </resources>
                    new_strings = f'    <string name="ai_analyst_title">{title}</string>\n    <string name="ai_analyst_subtitle">{subtitle}</string>\n</resources>'
                    content = content.replace("</resources>", new_strings)
            
            with open(path, "w", encoding="utf-8") as f:
                f.write(content)

# 2. Update ExampleRobolectricTest.kt
test_path = "app/src/test/java/com/cellzing/networktools/ExampleRobolectricTest.kt"
if os.path.exists(test_path):
    with open(test_path, "r", encoding="utf-8") as f:
        test_content = f.read()
    test_content = test_content.replace('assertEquals("تحكم الشبكة", appName)', 'assertEquals("CellZing", appName)')
    test_content = test_content.replace('assertEquals("NetControl", appName)', 'assertEquals("CellZing", appName)')
    with open(test_path, "w", encoding="utf-8") as f:
        f.write(test_content)

print("Strings and tests fixed successfully!")
