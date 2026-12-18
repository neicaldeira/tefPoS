# PinPDV × Smart TEF × tefPoS

Levantado no código do Varejo Forte v2 (`app/Services/PinPdv`, `app/Services/SmartTef`, `app/Services/Tef`) e na
documentação pública da PinPDV (docs.multipluscard.com.br). A documentação da API do Smart TEF não é pública; o
comportamento abaixo vem da integração que já roda no ERP e da análise do APK.

## Como o ERP usa cada um hoje

As duas integrações implementam a mesma interface `TefProvider` e gravam na mesma tabela `tef_charges`. A loja
escolhe uma (`stores.tef_provider`). O PDV web, a tela Integrações → Cobranças e o agendador não sabem qual está ligada.

| Recurso | PinPDV | Smart TEF |
| --- | --- | --- |
| TEF (cobrar no POS escolhido) | `POST /pos-venda` com `PinPdvId` | Cartão `CRD_UNICO` com `serial_pos` |
| Pré-venda | `POST /pre-venda`, para um POS (`PinPdvId`) ou para todos | Cartão `NRM` na fila de todos os POS, ou modo **Lupa** (o POS busca no ERP pelo número ou nome) |
| Vários pagamentos na pré-venda | **Não aceita.** O ERP divide em várias pré-vendas (`VF1-P30-1`, `-2`...) | Aceita (`allow_multi_payments`, `partial_payments`), **mas só se o suporte liberar** para o CNPJ |
| Dinheiro na pré-venda | Sim (`TipoPagamento` 1) | Não (só cartão/PIX) |
| Estorno pela API | **Não.** O operador estorna no app do POS | Sim (`SOL_EST` → `EST` / `REJ_EST`), mas PIX depende da credenciadora |
| Cancelar cobrança já iniciada no POS | Só com `forca=true` | Só à força; se pagar depois, o ERP estorna sozinho |
| Operador desistiu no POS | Não avisa | Cartão volta de `PROC_PAG` para `PDT`, o ERP percebe e cancela |
| Produtos no POS | Sim: o ERP **empurra** o catálogo (fila `pinpdv_products`, categoria = grupo, marca = fabricante) | Não |
| Impressão do ERP no POS | Sim: `PUT /venda/{id}/documento` (texto, imagem, QR code) | Existe no app (ordem `PRINT`), não usado pelo ERP |
| Aviso de resultado | Webhook **sem assinatura** (o ERP sempre reconsulta) | Webhook com token nosso |
| Limites | 1 chamada por segundo por token (429) | Cobra a partir de R$ 1,00; chaves de API por loja |
| Venda feita direto no POS | "Venda Expressa": só dá para consultar depois, sem itens e sem impressão | Não |
| Custo | Mensalidade PinPDV | Cerca de R$ 70/mês por POS |

## O melhor de cada um, no tefPoS

| Do | O que levamos |
| --- | --- |
| Smart TEF | Ciclo da ordem com trava (processar / concluir / rejeitar / liberar), aviso de desistência, estorno pela API, estorno automático de pagamento que chegou depois de a cobrança ser encerrada, vários pagamentos com parciais, busca de pré-venda no POS (Lupa) |
| PinPDV | Pré-venda dirigida a um POS ou para todos, dinheiro na pré-venda, catálogo de produtos no POS, impressão do ERP em blocos (texto, imagem, QR code) |

## Falhas que o tefPoS corrige

1. **Vários pagamentos sempre ligados.** Uma pré-venda = uma cobrança com parciais (cartões, PIX, dinheiro). Nada de
   dividir em várias pré-vendas nem de depender de liberação do suporte.
2. **Sem intermediário.** O ERP não chama API de terceiro: o POS fala direto com a `/api/pos/v1`. Acaba o limite de
   1 chamada por segundo, o polling do agendador nas APIs deles, os webhooks sem assinatura e a mensalidade por POS.
3. **Estorno pela API para tudo**, inclusive pré-venda, com o resultado voltando ao ERP. PIX da credenciadora que não
   estorna por API cai para devolução pela Hubdex quando a loja tiver.
4. **Catálogo puxado, não empurrado.** O POS baixa seções, produtos, preços e fotos por carga incremental (como o PDV
   Windows). Sem fila de envio, sem limite de chamadas e sem cadastro duplicado no portal de terceiro.
5. **Venda no POS com itens e nota.** Diferente da Venda Expressa, a venda feita no POS chega ao ERP com os itens,
   baixa estoque e volta com a NFC-e para imprimir.
6. **Sem valor mínimo** de R$ 1,00 (vale o mínimo da credenciadora).
7. **Pagamento parcial salvo a cada parte.** Se o app cair no meio de uma pré-venda com dois cartões, o primeiro já
   está no ERP; ao voltar, o POS continua de onde parou.

## Impacto no Varejo Forte (mínimo)

Reaproveita sem mudança: `TefProvider`, `TefBase` (partes, `settlePresale`, `closePresaleGroup`, lançamento à mão,
falta que volta ao carrinho), `tef_charges`, o PDV web, Integrações → Cobranças, `SaleService`, `FiscalService`,
`DanfceData`, o padrão de ativação e carga da `/api/pdv/v1`.

O que é novo:

| Peça | Descrição |
| --- | --- |
| `app/Services/TefPos/TefPosService.php` | Terceiro `TefProvider` (chave `tefpos`). Em vez de chamar API externa, grava a ordem para o POS e lê o que o POS devolveu. Bem menor que os outros dois. |
| `TefCharge::PROVIDERS` | Acrescenta `'tefpos' => 'tefPoS'` |
| Migration da loja | `tefpos_tef`, `tefpos_presale`, `tefpos_products` (como os campos `pinpdv_*` e `smarttef_*`) |
| Migration `pos_terminals` | Terminal, loja, número de série, modelo, credenciadora, hash do token, token do push, último contato |
| Parciais | Ficam em `tef_charges.transactions` (JSON que o Smart TEF já usa para `partial_payments`); sem tabela nova |
| `Api/PosController` + rotas `/api/pos/v1` | Ativação, configuração, ordens, pré-vendas, carga, vendas, logs |
| Tela Integrações → tefPoS | Ligar recursos, gerar QR de ativação, listar e bloquear terminais |
| Flag de produto | Reaproveitar a ideia da flag `pinpdv` ("mostrar no Smart POS"), com opção na loja de mostrar todos |
| Push | Envio FCM quando entra ordem. O `app/Services/Push` atual é só Web Push (navegador), então o FCM é novo |
