import os
import shutil
import json
import re

old_pkg = "com.example"
new_pkg = "com.cellzing.networktools"

# 1. Update build.gradle.kts
gradle_path = "app/build.gradle.kts"
if os.path.exists(gradle_path):
    with open(gradle_path, "r", encoding="utf-8") as f:
        content = f.read()
    content = content.replace('namespace = "com.example"', 'namespace = "com.cellzing.networktools"')
    content = re.sub(r'applicationId\s*=\s*"[^"]+"', 'applicationId = "com.cellzing.networktools"', content)
    with open(gradle_path, "w", encoding="utf-8") as f:
        f.write(content)

# 2. Update settings.gradle.kts
settings_path = "settings.gradle.kts"
if os.path.exists(settings_path):
    with open(settings_path, "r", encoding="utf-8") as f:
        content = f.read()
    content = re.sub(r'rootProject\.name\s*=\s*"[^"]+"', 'rootProject.name = "CellZing"', content)
    with open(settings_path, "w", encoding="utf-8") as f:
        f.write(content)

# 3. Update metadata.json
meta_path = "metadata.json"
if os.path.exists(meta_path):
    with open(meta_path, "r", encoding="utf-8") as f:
        content = f.read()
    try:
        data = json.loads(content)
        data["name"] = "CellZing"
        with open(meta_path, "w", encoding="utf-8") as f:
            json.dump(data, f, indent=2, ensure_ascii=False)
    except Exception as e:
        print("Error updating metadata.json:", e)

# 4. Update all strings.xml files
for root, dirs, files in os.walk("app/src/main/res"):
    for file in files:
        if file == "strings.xml":
            path = os.path.join(root, file)
            with open(path, "r", encoding="utf-8") as f:
                content = f.read()
            content = re.sub(r'<string name="app_name">[^<]+</string>', '<string name="app_name">CellZing</string>', content)
            with open(path, "w", encoding="utf-8") as f:
                f.write(content)

# 5. Move source directories and update package/import statements
for source_root in ["app/src/main/java", "app/src/test/java", "app/src/androidTest/java"]:
    src_dir = os.path.join(source_root, "com", "example")
    dst_dir = os.path.join(source_root, "com", "cellzing", "networktools")
    if os.path.exists(src_dir):
        os.makedirs(dst_dir, exist_ok=True)
        for item in os.listdir(src_dir):
            s = os.path.join(src_dir, item)
            d = os.path.join(dst_dir, item)
            if os.path.exists(d):
                if os.path.isdir(d):
                    shutil.copytree(s, d, dirs_exist_ok=True)
                    shutil.rmtree(s)
                else:
                    os.remove(d)
                    shutil.move(s, d)
            else:
                shutil.move(s, d)
        try:
            os.rmdir(src_dir)
            os.rmdir(os.path.join(source_root, "com"))
        except:
            pass

# 6. Walk through all files in app/src and update package / imports references
for root, dirs, files in os.walk("app/src"):
    for file in files:
        if file.endswith((".kt", ".java", ".xml", ".pro")):
            path = os.path.join(root, file)
            with open(path, "r", encoding="utf-8", errors="ignore") as f:
                text = f.read()
            new_text = text.replace("package com.example", "package com.cellzing.networktools")
            new_text = new_text.replace("import com.example", "import com.cellzing.networktools")
            new_text = new_text.replace("com.example", "com.cellzing.networktools")
            if new_text != text:
                with open(path, "w", encoding="utf-8") as f:
                    f.write(new_text)

print("Refactoring completed successfully!")
