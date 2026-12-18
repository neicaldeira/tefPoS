# API `/api/pos/v1` (rascunho)

Contrato entre o app tefPoS e o ERP Varejo Forte v2. Segue o estilo da `/api/pdv/v1` (PDV Windows): nomes em
português, valores como texto decimal (`"12.34"`), datas ISO 8601, `uuid` gerado no POS para tudo que grava.
Será fechado na etapa 1, junto com a implementação no Varejo Forte. **A parte já implementada (ativação, configuração e
ordens) está documentada em `v2/docs/POS-ANDROID.md` do repositório `varejoforte`, que vale sobre este rascunho.** Lá a
pré-venda usa as mesmas rotas `/ordens` (tipo `prevenda`), em vez das rotas `/prevendas` abaixo.

## Autenticação

| Rota | Descrição |
| --- | --- |
| `POST /ativacao` | `{chave, numero_serie, modelo, credenciadora, versao_app, token_push}` → `{token, terminal, loja}`. A chave vem do QR Code gerado no ERP. O ERP guarda só o hash do token. |
| `POST /sessao` | Login do operador: `{usuario, senha}` → `{id_operador, nome, permissoes}`. |
| `GET /status` | Terminal ativo/bloqueado, hora do servidor, configuração mudou, versão nova do app. |
| `GET /configuracao` | Loja (nome, CNPJ, endereço do cupom), recursos ligados (`tef`, `prevenda`, `catalogo`), formas de pagamento, regras (desconto máximo, quiosque, PIX pela Hubdex ou pela credenciadora). |

Demais rotas: `Authorization: Bearer <token>`. Terminal bloqueado → 403 e o app se desativa.

## Ordens (cobranças vindas do ERP)

| Rota | Descrição |
| --- | --- |
| `GET /ordens` | Fila do terminal (e as da loja sem terminal definido). Tipos: `cobranca`, `estorno`, `impressao`. |
| `POST /ordens/{id}/processar` | Trava a ordem para este terminal (409 se outro já pegou). |
| `POST /ordens/{id}/concluir` | Resultado aprovado: `{uuid, tipo_pagamento, bandeira, nsu, autorizacao, parcelas, valor, comprovante}`. |
| `POST /ordens/{id}/rejeitar` | Negada ou erro: `{uuid, motivo, codigo_credenciadora}`. |
| `POST /ordens/{id}/liberar` | Operador desistiu antes de cobrar: volta para a fila. |

Do Smart TEF: se o POS chamou `processar` e depois `liberar`, o PDV web fica sabendo na hora (hoje o ERP deduz isso
pela volta de `PROC_PAG` para `PDT`). Se chegar `concluir` de uma cobrança já encerrada no ERP (cancelada à força ou
sem resposta), o ERP cria uma ordem de `estorno` para o mesmo terminal.

Estado no ERP: `tef_charges.status` (`waiting` → `approved` / `denied` / `cancelled` / `error`), estorno em
`refund_status`. Repetir `concluir` com o mesmo `uuid` devolve o mesmo resultado.

Push (FCM): `{evento: "ordem_nova" | "ordem_cancelada" | "configuracao", id}`. Só avisa; o POS sempre consulta a API.

## Pré-venda (delivery)

| Rota | Descrição |
| --- | --- |
| `GET /prevendas?busca=` | Pré-vendas abertas: as dirigidas a este terminal e as da loja inteira (como a PinPDV). Com `busca`, procura por número do carrinho, número da venda ou nome do cliente (como a Lupa do Smart TEF). Traz número, cliente, endereço, total, já pago e falta. |
| `GET /prevendas/{id}` | Itens, pagamentos já feitos e o que falta. |
| `POST /prevendas/{id}/reservar` | Trava a pré-venda para este terminal enquanto o cliente paga (expira em 15 min). |
| `POST /prevendas/{id}/pagamentos` | Uma parte paga: `{uuid, forma, valor, troco, nsu, bandeira, autorizacao, parcelas}`. Guardada a cada parte em `tef_charges.transactions`, para não perder o que já foi pago se o app cair. Sem limite de partes e sem depender de liberação (falha da PinPDV e do Smart TEF). Dinheiro também entra como parte. |
| `POST /prevendas/{id}/fechar` | `{uuid, cpf_cnpj_nota, nome_nota}` → o ERP confere a soma, finaliza a venda e emite a NFC-e (se a loja usa o fluxo digital). Resposta igual à de `POST /vendas`. |
| `POST /prevendas/{id}/liberar` | Desistiu: tira a reserva. Se já houve parte paga, a venda volta ao carrinho do PDV com o que foi pago e o que falta (regra atual do `TefBase::closePresaleGroup`). |

## Catálogo e venda no POS

| Rota | Descrição |
| --- | --- |
| `GET /carga/secoes` | `{id, nome, ordem, foto}` |
| `GET /carga/produtos` | `{id, codigo, codigo_barras, descricao, id_secao, unidade, preco, pesavel, foto, foto_atualizada_em, inativo}` (preço da loja do terminal, com oferta valendo) |
| `GET /carga/formas_pagamento` | `{id, nome, tipo: dinheiro|credito|debito|pix|outros, credenciadora: bool}` |
| `GET /fotos/{id_produto}?tamanho=300` | Miniatura da foto (o app guarda em cache). |
| `POST /vendas` | `{uuid, id_operador, itens[{id_produto, quantidade, preco, desconto}], pagamentos[{forma, valor, troco, nsu, bandeira, autorizacao, parcelas}], cpf_cnpj_nota, observacao}` |

Carga incremental como na `/api/pdv/v1`: `desde`, `proximo_cursor`, `excluidos`.

Resposta de `POST /vendas` e de `fechar` pré-venda:

```json
{
  "status": "recebida | duplicada | rejeitada",
  "id_venda": 123,
  "numero": "000123",
  "mensagem": null,
  "nfce": {
    "status": "autorizada | pendente | contingencia | rejeitada",
    "chave": "...", "protocolo": "...", "qrcode": "...", "url_consulta": "..."
  },
  "impressao": [
    {"tipo": "texto", "conteudo": "...", "alinhamento": "centro", "negrito": true},
    {"tipo": "qrcode", "conteudo": "..."},
    {"tipo": "avancar", "linhas": 3}
  ]
}
```

`impressao` é o cupom pronto em blocos simples (texto, QR code, imagem, avançar papel), montado pelo ERP a partir do
`DanfceData`. Assim o layout do DANFCE fica num lugar só e cada `PrinterGateway` só sabe imprimir esses blocos.
Também é o formato das ordens do tipo `impressao`.

## Outros

| Rota | Descrição |
| --- | --- |
| `POST /logs` | Erros e eventos do app (com `uuid_venda` quando houver). |
| `GET /versoes/ultima` | Versão do APK por credenciadora (quando não vier pela loja de apps dela). |
