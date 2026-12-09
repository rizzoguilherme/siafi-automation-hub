@echo off
rem Abre o Siafi Automation Hub com o Java assinado que vai junto (pasta jre). Nao precisa de Java instalado.
start "" "%~dp0jre\bin\javaw.exe" --enable-native-access=ALL-UNNAMED -cp "%~dp0app\*" br.tesouraria.siafi.app.Main
