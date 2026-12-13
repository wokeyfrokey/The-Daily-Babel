@echo off
setlocal EnableExtensions

rem ===========================================================================
rem  The Daily Babel - one-click Google Colab bundle builder
rem
rem  Produces laboratory\temp\babel_colab_bundle.zip containing exactly the
rem  artifacts the M7 factory notebook needs:
rem
rem    laboratory/                                   (excluding temp, raw_data,
rem                                                  out, __pycache__, .venv,
rem                                                  and *.jsonl caches; Colab
rem                                                  regenerates out/ itself)
rem    verifier/                                     (including grammar_rules/
rem                                                  n5_core.json..n1_core.json
rem                                                  and scripts/, no __pycache__)
rem    shared/src/commonMain/sqldelight/.../BabelDatabase.sq
rem    clients/android-app/src/main/assets/daily_babel.db
rem    MANIFEST.json                                 (git SHA + DB fingerprint)
rem
rem  Robocopy diagnostics go to laboratory\temp\robocopy.log and are printed on
rem  failure. Runs from any working directory: it always switches to the repo
rem  root, and it never passes a raw path into a PowerShell string literal (all
rem  paths reach PowerShell as environment variables, so apostrophes in the
rem  repository path cannot break the quoting).
rem ===========================================================================

cd /d "%~dp0\..\.."

set "ROOT=%CD%"
set "TMPDIR=%ROOT%\laboratory\temp"
set "STAGING=%TMPDIR%\staging"
set "BUNDLE=%TMPDIR%\babel_colab_bundle.zip"
set "LOG=%TMPDIR%\robocopy.log"
set "MANIFEST_TOOL=%TMPDIR%\make_manifest.py"
set "SQ_CONTRACT=%ROOT%\shared\src\commonMain\sqldelight\com\dailybabel\db\BabelDatabase.sq"
set "BUNDLED_DB=%ROOT%\clients\android-app\src\main\assets\daily_babel.db"

echo.
echo ============================================================
echo  The Daily Babel - Colab bundle
echo  repo: %ROOT%
echo ============================================================
echo.

if not exist "%ROOT%\laboratory\packs\ja\src\download_sources.py" goto :not_a_repo
if not exist "%SQ_CONTRACT%" goto :missing_sq
if not exist "%BUNDLED_DB%" goto :missing_db
if not exist "%MANIFEST_TOOL%" goto :missing_tool
where python >nul 2>nul
if errorlevel 1 goto :no_python

echo [1/7] Cleaning previous staging + bundle + log...
if exist "%STAGING%" rmdir /s /q "%STAGING%"
if exist "%BUNDLE%" del /q "%BUNDLE%"
if exist "%LOG%" del /q "%LOG%"
mkdir "%STAGING%" 2>nul

echo [2/7] Staging laboratory\ ...
rem laboratory\temp is excluded by absolute path (it also holds the staging tree).
rem out\ and *.jsonl are the factory's own outputs (208 MB of full-dump parses).
rem The Colab notebook regenerates them in cell 4 (`build_full_jlpt.py --refresh`),
rem so bundling them only triples the zip without changing the result. smoke_seed_*
rem sheets are dev-only fabricated fixtures and must never reach a bundle.
robocopy "%ROOT%\laboratory" "%STAGING%\laboratory" /E /R:1 /W:1 /NDL /NJH /NJS /NP /XD "%TMPDIR%" raw_data out __pycache__ .venv /XF *.pyc *.jsonl >> "%LOG%" 2>&1
if errorlevel 8 goto :copy_failed

echo [3/7] Staging verifier\ ...
robocopy "%ROOT%\verifier" "%STAGING%\verifier" /E /R:1 /W:1 /NDL /NJH /NJS /NP /XD __pycache__ /XF *.pyc smoke_seed_* >> "%LOG%" 2>&1
if errorlevel 8 goto :copy_failed

echo [4/7] Staging SQL contract + bundled database...
mkdir "%STAGING%\shared\src\commonMain\sqldelight\com\dailybabel\db" 2>nul
copy /y "%SQ_CONTRACT%" "%STAGING%\shared\src\commonMain\sqldelight\com\dailybabel\db\BabelDatabase.sq" >nul
if errorlevel 1 goto :copy_failed
mkdir "%STAGING%\clients\android-app\src\main\assets" 2>nul
copy /y "%BUNDLED_DB%" "%STAGING%\clients\android-app\src\main\assets\daily_babel.db" >nul
if errorlevel 1 goto :copy_failed

rem Hard gate: every required path must exist before we compress.
echo [5/7] Verifying required bundle contents...
if not exist "%STAGING%\laboratory\packs\ja\src\download_sources.py" goto :incomplete
if not exist "%STAGING%\laboratory\packs\ja\src\build_full_jlpt.py" goto :incomplete
if not exist "%STAGING%\verifier\packs\ja\scripts\build_verified_db.py" goto :incomplete
if not exist "%STAGING%\shared\src\commonMain\sqldelight\com\dailybabel\db\BabelDatabase.sq" goto :incomplete
if not exist "%STAGING%\clients\android-app\src\main\assets\daily_babel.db" goto :incomplete
if not exist "%STAGING%\verifier\packs\ja\grammar_rules\n5_core.json" goto :incomplete_grammar
if not exist "%STAGING%\verifier\packs\ja\grammar_rules\n4_core.json" goto :incomplete_grammar
if not exist "%STAGING%\verifier\packs\ja\grammar_rules\n3_core.json" goto :incomplete_grammar
if not exist "%STAGING%\verifier\packs\ja\grammar_rules\n2_core.json" goto :incomplete_grammar
if not exist "%STAGING%\verifier\packs\ja\grammar_rules\n1_core.json" goto :incomplete_grammar
rem The whole point of the exclusion: no parse output may ride along.
if exist "%STAGING%\laboratory\packs\ja\out" goto :incomplete_cache
if exist "%STAGING%\laboratory\packs\ja\out\sentence_pairs.jsonl" goto :incomplete_cache

echo [6/7] Writing MANIFEST.json (git provenance + DB fingerprint)...
python "%MANIFEST_TOOL%" "%ROOT%" "%STAGING%\MANIFEST.json"
if errorlevel 1 goto :manifest_failed
if not exist "%STAGING%\MANIFEST.json" goto :manifest_failed

echo [7/7] Compressing to babel_colab_bundle.zip...
set "PS_STAGING=%STAGING%"
set "PS_BUNDLE=%BUNDLE%"
powershell -NoProfile -ExecutionPolicy Bypass -Command "$ErrorActionPreference = 'Stop'; Add-Type -AssemblyName System.IO.Compression.FileSystem; if (Test-Path -LiteralPath $env:PS_BUNDLE) { Remove-Item -LiteralPath $env:PS_BUNDLE -Force }; [System.IO.Compression.ZipFile]::CreateFromDirectory($env:PS_STAGING, $env:PS_BUNDLE, [System.IO.Compression.CompressionLevel]::Optimal, $false)"
if errorlevel 1 goto :zip_failed
if not exist "%BUNDLE%" goto :zip_failed

echo.
echo Cleaning staging tree + log...
rmdir /s /q "%STAGING%"
if exist "%LOG%" del /q "%LOG%"

for %%F in ("%BUNDLE%") do echo Bundle: %%~fF  (%%~zF bytes^)
echo.
echo Open https://colab.research.google.com , upload the notebook and this zip,
echo then Runtime -^> Run all. See laboratory\temp\COLAB_SETUP.md for details.
echo.

start "" explorer.exe "%TMPDIR%"
endlocal
exit /b 0

:not_a_repo
echo ERROR: run this from inside the The-Daily-Babel checkout (laboratory\packs\ja not found).
exit /b 1
:missing_sq
echo ERROR: missing shared\src\commonMain\sqldelight\com\dailybabel\db\BabelDatabase.sq
exit /b 1
:missing_db
echo ERROR: missing clients\android-app\src\main\assets\daily_babel.db
echo        That database is gitignored (.gitignore:54), so no clone contains it.
echo        Generate it first:
echo            python verifier\packs\ja\scripts\build_verified_db.py --seed-smoke-test
echo        (it copies daily_babel.db + licenses.json into the assets folder),
echo        or copy them back from a previous Colab run per COLAB_SETUP.md.
exit /b 1
:missing_tool
echo ERROR: missing laboratory\temp\make_manifest.py - the packaging helper is not checked out.
exit /b 1
:no_python
echo ERROR: python is not on PATH; it is required to write MANIFEST.json.
exit /b 1
:copy_failed
echo ERROR: robocopy/copy failed while staging artifacts.
echo ------ robocopy.log ------
if exist "%LOG%" type "%LOG%"
echo ------ end robocopy.log ------
echo The log is kept for inspection at laboratory\temp\robocopy.log
exit /b 1
:incomplete
echo ERROR: staging is missing one of the required code/contract/database paths.
if exist "%LOG%" echo See laboratory\temp\robocopy.log for the file-level copy log.
exit /b 1
:incomplete_grammar
echo ERROR: staging is missing a grammar rule file (n5/n4/n3/n2/n1_core.json).
if exist "%LOG%" echo See laboratory\temp\robocopy.log for the file-level copy log.
exit /b 1
:incomplete_cache
echo ERROR: staging contains laboratory\packs\ja\out - the parse-cache exclusion broke.
echo        Remove "out" from /XD in this script's robocopy call and rebuild.
exit /b 1
:manifest_failed
echo ERROR: failed to produce MANIFEST.json (unreadable or corrupt asset database?).
exit /b 1
:zip_failed
echo ERROR: failed to create babel_colab_bundle.zip
exit /b 1
