# Arquitetura

## Visão geral

```
PDV web / ERP Varejo Forte (Laravel v2)
   │  TefProvider "tefpos" (ao lado de pinpdv e smarttef)
   │  API /api/pos/v1  ── push (FCM) ──┐
   ▼                                    ▼
                 App tefPoS (Android, Smart POS)
                   │  AcquirerGateway (um adaptador por credenciadora)
                   ▼
        App de pagamento da credenciadora (Getnet, Stone, Cielo, PagBank...)
                   + impressora do POS
```

- O **ERP é a fonte da verdade**: preços, estoque, numeração e emissão da NFC-e ficam lá. O POS não assina nota.
- O **POS inicia a conversa**: recebe aviso por push (FCM) e, como reserva, consulta a API a cada 30 s.
- O app **nunca lê o cartão**: chama o app oficial da credenciadora (deeplink/Intent ou SDK) e recebe o resultado.

## O que já existe no Varejo Forte e será reaproveitado

Levantado no repositório `neicaldeira/varejoforte` (v2):

| Peça | Onde | Uso no tefPoS |
| --- | --- | --- |
| Interface `TefProvider` (TEF, pré-venda, estorno, checagem) | `app/Services/Tef/TefProvider.php` | Nova implementação `TefPosService` com chave `tefpos`. O PDV web passa a usar o nosso POS sem mudar de tela. |
| Cobranças `tef_charges` (status `waiting`, `approved`, `denied`, `cancelled`, `error`, `manual`; estorno `requested`, `refunded`...) | `app/Models/Tenant/TefCharge.php` | Mesma tabela, `provider = tefpos`. |
| Pré-venda em partes (`sendPresale`, grupo de cobranças) | `SmartTefService`, `TefBase` | Mesma regra; a diferença é que o POS fecha a venda. |
| API do PDV Windows `/api/pdv/v1` (ativação por chave, token por caixa, carga paginada, `POST /vendas`) | `PdvDesktopController`, `app/Services/PdvDesktop/*` | Modelo para a `/api/pos/v1`: mesma ativação, mesmo formato de carga incremental (`desde`, `excluidos`, cursor). |
| Produtos com seção (`ProductSection`) e foto (`image_path`, `ProductImage`) | `app/Models/Tenant/Product.php` | Catálogo do POS. |
| Finalização da venda e NFC-e (`SaleService`, `FiscalService`, `DanfceData`) | `app/Services/Pdv`, `app/Services/Fiscal` | O POS manda a venda; o ERP numera, emite e devolve os dados do DANFCE para imprimir. |
| PIX pela Hubdex (`/pix`) | `PdvDesktop/PixService.php` | Opção de PIX sem a credenciadora (QR na tela do POS). |

Diferença importante em relação ao PDV Windows: lá o caixa numera a NFC-e e trabalha off-line. No POS, **quem numera
e emite é o ERP** (o POS precisa de internet para fechar venda com nota). Isso simplifica muito o app.

## App Android

- **Kotlin + Jetpack Compose**, MVVM, Coroutines/Flow, Hilt, Retrofit/OkHttp, Room, WorkManager, FCM, ML Kit (QR).
- `minSdk` 22 a 25 (vários Smart POS ainda rodam Android 7); confirmar por modelo na etapa 6.

### Visual

As telas seguem o visual do **PDV online** (Varejo Forte v2) e do **PDV Windows**: mesmas cores, tipografia e
disposição de carrinho, total e pagamentos, adaptadas à tela pequena da maquininha (decisão do Nei, 2026-12-18).

### Módulos

| Módulo | Conteúdo |
| --- | --- |
| `app` | Telas, navegação, injeção de dependência |
| `core:api` | Cliente da `/api/pos/v1`, autenticação do terminal |
| `core:data` | Room: catálogo, fila de ordens, **outbox** de resultados |
| `core:sync` | Push + polling, carga incremental do catálogo, reenvio da outbox (WorkManager) |
| `feature:orders` | Fila de cobranças/estornos/impressões vindas do ERP |
| `feature:presale` | Pré-venda com vários pagamentos |
| `feature:catalog` | Catálogo, carrinho e venda no POS |
| `acquirer:api` | Interface `AcquirerGateway` e `PrinterGateway` |
| `acquirer:simulator` | Credenciadora simulada (aprova/nega por valor), para desenvolver sem maquininha |
| `acquirer:getnet`, `acquirer:stone`, ... | Um adaptador por credenciadora |

Cada credenciadora é um **flavor** do Gradle: `./gradlew assembleGetnetRelease` gera o APK que vai para a loja de apps
daquela maquininha.

```kotlin
interface AcquirerGateway {
    suspend fun pay(req: PaymentRequest): PaymentResult       // crédito, débito, PIX; parcelas
    suspend fun refund(req: RefundRequest): PaymentResult
    suspend fun lastTransaction(): PaymentResult?            // recuperar quando o app caiu no meio
    fun adminFunctions(): List<AdminFunction>                 // reimpressão, teste de comunicação...
}
interface PrinterGateway {
    suspend fun print(doc: PrintDocument)                     // texto, QR code, imagem
}
```

## Regras que evitam cobrança em dobro ou perdida

1. **Travar antes de cobrar:** o POS chama `processar` na ordem; a API só deixa um terminal pegar cada ordem.
2. **Salvar antes de avisar:** o resultado da credenciadora vai primeiro para a outbox local; só sai de lá quando a
   API confirma o recebimento. Ao abrir, o app reenvia o que ficou e consulta `lastTransaction()`.
3. **Idempotência:** toda chamada que grava leva um `uuid` gerado no POS. Reenviar o mesmo `uuid` devolve o mesmo
   resultado, sem duplicar pagamento, venda ou nota.
4. **Valores em centavos** (inteiro) no app; na API, texto decimal com 2 casas (como a `/api/pdv/v1`).
