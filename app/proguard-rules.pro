# Regras do R8 para o build de release.
# Hoje não é preciso regra própria: o app não faz reflexão nas próprias classes, e o que precisa de
# reflexão já vem protegido por regras de fora deste arquivo:
#  - Activity e receivers do manifesto: regras geradas pelo AGP;
#  - BolaoViewModel(Application), criado por viewModel(): regras do lifecycle-viewmodel;
#  - enums salvos em rememberSaveable (Serializable): regra padrão de enum do proguard-android-optimize;
#  - kotlinx-coroutines e okhttp: regras de consumo das próprias bibliotecas (o Coil 2.7 não precisa).
# Crash que só acontece no release: decifre o stack trace com o mapping.txt.gz anexado ao Release
# (retrace, do Android SDK: build-tools/<versão>/retrace) e só então acrescente aqui a regra que faltou.
