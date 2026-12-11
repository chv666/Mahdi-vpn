import pathlib, shutil
main = pathlib.Path("V2rayNG/app/src/main")
(main / "assets").mkdir(exist_ok=True)
(main / "java/com/v2ray/ang").mkdir(parents=True, exist_ok=True)
shutil.copy("app.html", main / "assets/app.html")
shutil.copy("MehdiActivity.java", main / "java/com/v2ray/ang/MehdiActivity.java")
man = main / "AndroidManifest.xml"
x = man.read_text().replace('<category android:name="android.intent.category.LAUNCHER" />', "")
activity = '''<activity android:name="com.v2ray.ang.MehdiActivity" android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>'''
assert "</application>" in x
man.write_text(x.replace("</application>", activity))
