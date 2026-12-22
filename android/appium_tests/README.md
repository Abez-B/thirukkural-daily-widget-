# Appium Test Suite

Tests:
1. All 1,330 Kurals in `thirukural.db` (strict 4+3 seers, zero `<br>`, zero unassigned/tofu codepoints).
2. Main dashboard Kural & widget preview rendering.
3. Customization hub: all 8 themes (including Sakura), Kural Font Size slider, Explanation Font Size slider, Opacity slider, and Save.
4. Hierarchical Browse (`Paal -> Adhigaram -> Kural`), Kural number search (`25`, `648`, `1264`), and Detail screen.

## Run
1. Start Appium server:
   ```powershell
   appium
   ```
2. Run pytest (in another terminal, with your phone connected via USB debugging and the updated APK installed):
   ```powershell
   pytest C:\thirukkural-daily-widget-\android\appium_tests\test_app.py -v
   ```
