Font Files Required for Internationalization
============================================

Download the following TTF font files and place them in this directory (res/font/):

1. NotoSansJP-Regular.ttf (Japanese)
   Source: https://github.com/googlefonts/noto-cjk/raw/main/Sans/OTF/Japanese/NotoSansCJKjp-Regular.otf
   Or: https://fonts.google.com/noto/specimen/Noto+Sans+JP

2. NotoSansKR-Regular.ttf (Korean)
   Source: https://github.com/googlefonts/noto-cjk/raw/main/Sans/OTF/Korean/NotoSansCJKkr-Regular.otf
   Or: https://fonts.google.com/noto/specimen/Noto+Sans+KR

3. NotoSansThai-Regular.ttf (Thai)
   Source: https://fonts.google.com/noto/specimen/Noto+Sans+Thai

4. NotoSansArabic-Regular.ttf (Arabic)
   Source: https://fonts.google.com/noto/specimen/Noto+Sans+Arabic

5. NotoSansVietnamese-Regular.ttf (Vietnamese - uses Latin Extended)
   Source: https://fonts.google.com/noto/specimen/Noto+Sans
   (Standard Noto Sans covers Vietnamese)

6. NotoSansSC-Regular.ttf (Simplified Chinese - fallback)
   Source: https://github.com/googlefonts/noto-cjk/raw/main/Sans/OTF/SimplifiedChinese/NotoSansCJKsc-Regular.otf

7. NotoSansTC-Regular.ttf (Traditional Chinese - fallback)
   Source: https://github.com/googlefonts/noto-cjk/raw/main/Sans/OTF/TraditionalChinese/NotoSansCJKtc-Regular.otf

Note: Convert .otf to .ttf if needed using fonttools or online converter.

After downloading, rename files to match the names in font_families.xml:
- NotoSansJP-Regular.ttf
- NotoSansKR-Regular.ttf
- NotoSansThai-Regular.ttf
- NotoSansArabic-Regular.ttf
- NotoSans-Regular.ttf (for Vietnamese and Latin Extended)
- NotoSansSC-Regular.ttf
- NotoSansTC-Regular.ttf

Then the font_families.xml will work correctly.