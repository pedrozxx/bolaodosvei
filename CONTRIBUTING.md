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

**A chave tem de ser a mesma do APK que o pessoal já tem.** Com outra chave o Android recusa a atualização, e a pessoa precisa desinstalar, perdendo login, palpites e pontos guardados no aparelho. Se o APK distribuído até hoje é o `app-debug.apk` gerado no seu PC, a chave é a de debug desse PC: `~/.android/debug.keystore`, alias `androiddebugkey`, senhas `android`. O workflow confere a impressão digital (SHA-256) do certificado e se recusa a publicar se não bater.

**Cuidado com esse arquivo.** Quem tiver a chave assina um APK que instala por cima do app de todo mundo e herda os dados dele; na chave de debug a senha é pública, então o arquivo sozinho basta. Por isso:
- cadastre os segredos num Environment `release` (*Settings → Environments*) com regra de implantação só para tags `v*`;
- guarde a cópia de segurança cifrada (num gerenciador de senhas, por exemplo): sem ela, nenhuma versão futura instala por cima;
- depois de cadastrar, você pode tirar a chave de `~/.android/`: o Android Studio gera outra de debug para o dia a dia (o build local deixa de instalar por cima do app do Release, como deve ser);
- trocar por uma chave nova sem desinstalar é possível com a rotação do APK Signature Scheme v3 (`apksigner rotate`), que vale do Android 9 em diante.

**Uma vez só:** crie o Environment `release` em *Settings → Environments* (regra: só tags `v*`) e cadastre nele:

```bash
# 1. A impressão digital da chave (o workflow aceita com ou sem ":" e maiúsculas)
keytool -list -v -keystore ~/.android/debug.keystore -storepass android | grep SHA256
gh variable set ANDROID_CERT_SHA256 --env release --body "AB:CD:...:EF"

# 2. A chave e as senhas
base64 -w0 ~/.android/debug.keystore | gh secret set ANDROID_KEYSTORE_BASE64 --env release   # no macOS: base64 -i ~/.android/debug.keystore
gh secret set ANDROID_KEYSTORE_PASSWORD --env release --body android
gh secret set ANDROID_KEY_ALIAS --env release --body androiddebugkey
gh secret set ANDROID_KEY_PASSWORD --env release --body android
```
No Windows (PowerShell), o `keytool` vira `keytool -list -v -keystore "$env:USERPROFILE\.android\debug.keystore" -storepass android` e o base64 vira `[Convert]::ToBase64String([IO.File]::ReadAllBytes("$env:USERPROFILE\.android\debug.keystore")) | gh secret set ANDROID_KEYSTORE_BASE64 --env release`.

Para conferir contra o APK que o pessoal instalou, o SHA-256 de `apksigner verify --print-certs BolaoDosVei.apk` (fica em `<Android SDK>/build-tools/<versão>/`) tem de ser o mesmo, ignorando `:` e maiúsculas.

**A cada versão:**

```bash
git tag v1.0.1
git push origin v1.0.1
```

O Release sai com `BolaoDosVei-1.0.1.apk` e o mapa do R8, `BolaoDosVei-1.0.1-mapping.txt.gz`, que decifra o stack trace de um crash do APK publicado (`retrace` do Android SDK). O `versionCode` vem da tag (`v1.2.3` → `10203`; a tag não aceita zero à esquerda e `Y`/`Z` vão até 99, para a ordem nunca inverter). Com a chave de debug cadastrada, a palavra `android` aparece como `***` nos logs do workflow: é o GitHub escondendo o valor do segredo.
