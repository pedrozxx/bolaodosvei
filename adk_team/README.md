# Bolão dos Véi — ADK 2.0 Agent Team (`adk_team/`)

Workflow multi-agente pronto para rodar fora do Antigravity usando [google/adk-python](https://github.com/google/adk-python):

- **Elephant Planner** (`gemini-4-neon`) → **Fan-out paralelo** (`android_data`, `android_ui`, `sync_server`, `ios_builder` em `gemini-4-hydrogen`) → **Goldfish Verifier** (modelo diferente + `output_schema` estruturado, máx. 2 rodadas).

## Como rodar localmente (`adk web`)
```powershell
python -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r adk_team/requirements.txt
$env:GEMINI_API_KEY = "sua-chave-gemini"
adk web
```
