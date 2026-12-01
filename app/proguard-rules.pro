# Regras do R8 para o build de release.
# O app não usa reflexão: Activity, receivers e serviços do manifesto já são mantidos pelo AGP,
# e Coil e kotlinx-coroutines trazem as próprias regras. Acrescente aqui só o que um crash de release pedir.
