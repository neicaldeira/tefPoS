# Desenvolvimento

## Módulos

| Módulo | O que tem | Precisa do Android SDK? |
| --- | --- | --- |
| `core:api` | Cliente da `/api/pos/v1` (OkHttp + kotlinx.serialization), modelos e leitura do QR de ativação | Não |
| `core:domain` | Centavos, carrinho, cupom, **outbox** e fluxo de cobrança (trava, cobra, grava, avisa) | Não |
| `acquirer:api` | `AcquirerGateway` e `PrinterGateway`: o que cada credenciadora implementa | Não |
| `acquirer:simulator` | Credenciadora simulada | Não |
| `app` | Telas (Compose), Room, WorkManager, leitor de QR; um flavor por credenciadora | Sim |

Os módulos sem Android compilam e testam em qualquer máquina com Java 17+: `./gradlew test`.
O `app` só entra no build quando há SDK (`ANDROID_HOME` ou `local.properties`).

## APK

- Android Studio: abrir a pasta, escolher a variante `simuladorDebug` e rodar.
- Linha de comando: `./gradlew :app:assembleSimuladorDebug` → `app/build/outputs/apk/simulador/debug/`.
- GitHub Actions (`.github/workflows/android.yml`): todo PR roda os testes e gera o APK do simulador como artefato
  (`vf-smart-simulador-debug`), para instalar num celular comum sem montar o ambiente.

## Credenciadora simulada

A regra vai pelos centavos do valor cobrado:

| Final | Resultado |
| --- | --- |
| ,51 | Negado (saldo insuficiente) |
| ,52 | Cancelado pelo cliente |
| ,53 | O app "cai" no meio; na próxima consulta da fila, a maquininha pergunta à credenciadora e conclui como aprovado |
| ,54 | Estorno recusado |
| outro | Aprovado |

O cupom sai numa janela na tela, em 32 colunas, como sairia no papel.

## Testar com o ERP local

1. No Varejo Forte (v2), Integrações → tefPoS: ligar o tefPoS na loja e cadastrar uma maquininha.
2. No celular, abrir o app, tocar em **Ler QR Code** e apontar para o QR da tela. No APK de debug dá para usar
   `http://` (ex.: `http://192.168.0.10:8000/api/pos/v1`).
3. No PDV online, cobrar no cartão escolhendo a maquininha: a cobrança aparece no app em até 30 s.

## Regras que o código garante

- **Trava antes de cobrar:** `processar` na ordem antes de chamar a credenciadora.
- **Grava antes de avisar:** antes de chamar a credenciadora fica um registro `CONSULTAR` na outbox; se o app cair,
  ao voltar pergunta à credenciadora e conclui ou libera. O resultado também vai para a outbox e só sai quando o ERP
  confirma. Sem internet, a fila tenta de novo a cada consulta e o WorkManager a cada 15 min com o app fechado.
- **uuid em tudo:** reenviar não duplica pagamento nem venda.

## Ainda não feito na etapa 2

- Push (FCM): depende do envio no ERP; por enquanto a fila consulta a cada 30 s.
- Envio de logs de erro ao ERP e modo quiosque.

## Teste contra o ERP de verdade

`core:domain` tem o `ErpLocalTest`, que faz o caminho do app sem a tela contra um Varejo Forte rodando (ativação,
cobrança do PDV web, pré-venda com crédito e dinheiro com troco, login do operador e venda no POS). Ele só roda com as
variáveis `TEFPOS_E2E_*` descritas no próprio arquivo; sem elas, é pulado.

## Pré-venda no app (etapa 4)

- **Receber** trava a pré-venda nesta maquininha. O topo mostra o que falta; cada parte (crédito com parcelas,
  débito, PIX ou dinheiro) é gravada no ERP na hora.
- Dinheiro acima do que falta vira troco. Cartão e PIX vão até o que falta.
- **Fechar venda** aparece quando não falta nada: o ERP finaliza, emite a NFC-e quando a loja emite e o cupom sai.
- **Deixar para depois** devolve a pré-venda à fila com o que já foi pago; outra maquininha pode terminar.
- Sem internet, a parte paga fica marcada "aguardando envio" e vai sozinha quando a conexão voltar.
- Com mais de 3 pré-vendas na fila, aparece a busca por carrinho ou cliente (como a Lupa do Smart TEF).
