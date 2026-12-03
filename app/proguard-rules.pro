# Regras do R8 para o build de release.
# Hoje não é preciso regra própria: o app não usa reflexão nas próprias classes, e o que precisa dela já vem
# protegido por regras de fora deste arquivo:
#  - Activity, receivers e FileProvider do manifesto: regras geradas pelo AGP;
#  - BolaoViewModel(Application), criado por viewModel(): regras do lifecycle-viewmodel;
#  - Workers do WorkManager (criados pelo nome da classe): regras de consumo do work-runtime;
#  - enums salvos em rememberSaveable: regra padrão de enum do proguard-android-optimize;
#  - kotlinx-coroutines e Coil: regras de consumo das próprias bibliotecas.
# Crash que só acontece no release: decifre o stack trace com o mapping.txt (app/build/outputs/mapping/release/)
# e só então acrescente aqui a regra que faltou.
