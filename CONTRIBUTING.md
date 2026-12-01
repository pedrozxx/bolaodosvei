# Contribuindo com o Bolão dos Véi

Obrigado pelo interesse em contribuir com o **Bolão dos Véi**! Este guia explica como configurar o ambiente, validar suas alterações e enviar um Pull Request.

## 1. Fluxo de Trabalho (Fork e Branch)

1. Faça um **fork** deste repositório para a sua conta do GitHub.
2. Clone o seu fork localmente:
   ```bash
   git clone https://github.com/SEU_USUARIO/bolaodosvei.git
   cd bolaodosvei
   ```
3. Crie uma branch descritiva a partir da `main`:
   ```bash
   git checkout -b feat/minha-melhoria
   # ou: fix/correcao-do-bug
   ```

## 2. Verificações Antes do Pull Request

Antes de abrir o PR, execute os checks correspondentes às áreas que você alterou:

- **Android** (requer JDK 17 e Android SDK 36; o Gradle 8.13 vem pelo wrapper):
  ```bash
  gradle testDebugUnitTest assembleDebug
  ```
  *(No Windows: `& "C:\Gradle\gradle-8.13\bin\gradle.bat" testDebugUnitTest assembleDebug`)*

- **Servidor Node.js** (requer Node.js >= 18):
  ```bash
  node --check server/server.js
  node --test server/server.test.js
  ```

- **iOS** (em macOS com XcodeGen):
  ```bash
  cd ios/BolaoDosVei && xcodegen generate
  ```

## 3. Diretrizes de Código

- Mantenha as regras de pontuação (`calculatePredictionPoints` em `Models.kt` / `Models.swift`) e o contrato de sincronização entre `AppRepository.kt`, `AppRepository.swift` e `server/server.js` consistentes.
- **Nunca** inclua chaves de API, tokens, senhas, arquivos de keystore, `local.properties` ou `server/salas_db.json` nos commits.
- Prefira alterações focadas e fáceis de revisar; evite refatorações fora do escopo da sua tarefa.
- Preserve comentários e docstrings existentes que não estejam relacionados à sua mudança.

## 4. Abrindo o Pull Request

1. Faça commit das suas alterações com mensagens claras.
2. Envie a branch para o seu fork (`git push origin feat/minha-melhoria`).
3. Abra o Pull Request para a branch `main`, preenchendo o template de PR com o resumo das mudanças e o checklist de testes executados.

## 5. Publicar uma versão do APK (mantenedor)

O workflow `android-release.yml` testa, gera o APK assinado e cria um Release com ele a cada tag `vX.Y.Z`.

**Uma vez só: a chave de assinatura.** O Android só instala por cima do app que a pessoa já tem se o APK novo for assinado com a **mesma chave** do anterior; com outra chave, a instalação é recusada e a pessoa precisa desinstalar, perdendo login, palpites e pontos guardados no aparelho.

- Se o APK que o pessoal tem é o `app-debug.apk` gerado no seu PC, a chave é a de debug desse PC: `~/.android/debug.keystore` (alias `androiddebugkey`, senhas `android`). Para conferir, o SHA-256 de `apksigner verify --print-certs BolaoDosVei.apk` tem de bater com o de `keytool -list -v -keystore ~/.android/debug.keystore -storepass android`.
- Guarde uma cópia da chave fora do PC: sem ela, nenhuma versão futura instala por cima.

Cadastre 4 segredos em *Settings → Secrets and variables → Actions*, ou pelo `gh`:

```bash
base64 -w0 ~/.android/debug.keystore | gh secret set ANDROID_KEYSTORE_BASE64   # no macOS: base64 -i ~/.android/debug.keystore
gh secret set ANDROID_KEYSTORE_PASSWORD --body android
gh secret set ANDROID_KEY_ALIAS --body androiddebugkey
gh secret set ANDROID_KEY_PASSWORD --body android
```
*(No Windows, o primeiro vira: `[Convert]::ToBase64String([IO.File]::ReadAllBytes("$env:USERPROFILE\.android\debug.keystore")) | gh secret set ANDROID_KEYSTORE_BASE64`)*

**A cada versão:**

```bash
git tag v1.0.1
git push origin v1.0.1
```

O Release sai com `BolaoDosVei-1.0.1.apk`. O `versionCode` vem da tag (`v1.2.3` → `10203`), então cada versão é maior que a anterior; o app de hoje tem `versionCode` 1, e qualquer tag a partir de `v1.0.1` já é atualização.
