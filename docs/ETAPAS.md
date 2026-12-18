# Etapas

Cada etapa termina com algo que dá para testar. Até a etapa 5 tudo roda com a **credenciadora simulada**, então
dá para avançar enquanto o credenciamento com a credenciadora real corre em paralelo (ele costuma demorar mais que o código).

## 0. Planejamento (este documento)

- Repositório, arquitetura e rascunho do contrato da API.
- **Decisões pendentes:** primeira credenciadora e modelo de maquininha para teste (ver final).

## 1. API no Varejo Forte (`/api/pos/v1`)

No repositório `varejoforte` (v2), seguindo o padrão da `/api/pdv/v1`:

- Cadastro do terminal POS no ERP (Configurações), chave de ativação em QR Code, bloqueio e troca de aparelho.
- `TefPosService` implementando `TefProvider` (chave `tefpos`): o PDV web e a tela de pré-venda passam a mandar
  cobranças para o nosso POS. Integrações → tefPoS na loja (ligar TEF, pré-venda, catálogo).
- Fila de ordens (cobrança, estorno, impressão) com processar/concluir/rejeitar/liberar e idempotência.
- Carga do catálogo: seções, produtos com preço da loja e URL da foto (miniatura), formas de pagamento.
- `POST /vendas` do POS: o ERP finaliza (estoque, financeiro), numera e emite a NFC-e e devolve os dados para impressão.
- Envio de push (FCM) quando uma ordem entra na fila.
- Testes automáticos (`php artisan test`).

**Entrega:** API testável por Postman/HTTP; documentação em `docs/POS-ANDROID.md` do Varejo Forte.

## 2. Núcleo do app

- Projeto Android (Kotlin, Compose), módulos e flavors (`simulator` primeiro).
- Ativação lendo o QR Code, login do operador, configuração da loja.
- Room, outbox, push + polling, envio de logs de erro.
- Modo quiosque (opcional por loja).

**Entrega:** APK `simulator` instalado num celular Android comum, ativado no ERP de teste.

## 3. Cobranças do ERP (substitui o Smart TEF / PinPDV)

- Fila de ordens no POS: cobrar (crédito, débito, PIX, parcelado), estornar, imprimir comprovante.
- Recuperação quando o app fecha no meio da cobrança.
- PDV web cobrando no POS de ponta a ponta.

**Entrega:** venda no PDV web paga no POS simulado, com estorno.

## 4. Pré-venda com vários pagamentos (delivery)

- Lista de pré-vendas abertas da loja; busca por número do pedido ou nome do cliente.
- Pagamento em partes: vários cartões, PIX, dinheiro (com troco); mostra o que falta.
- Fechamento: envia a venda à API, que confere os valores, finaliza e emite a NFC-e quando for o caso; o POS imprime.
- Se a internet cair depois de pago: fica na outbox e fecha quando voltar.

**Entrega:** pedido de delivery criado no ERP e fechado no POS com dois cartões, com NFC-e impressa.

## 5. Venda no POS (catálogo)

- Catálogo por seção com foto (cache local), busca, carrinho, quantidade e observação.
- Pagamento: PIX e cartão pela credenciadora; dinheiro fecha direto; mais de uma forma na mesma venda.
- Retorno da API com NFC-e: impressão imediata; reimpressão da última venda.

**Entrega:** venda completa no POS com NFC-e autorizada e impressa.

## 6. Primeira credenciadora real

- Credenciamento como parceiro, maquininha de desenvolvimento, documentação do SDK/deeplink.
- Adaptador `AcquirerGateway` + `PrinterGateway` da credenciadora.
- Homologação e publicação na loja de apps dela.

**Entrega:** APK homologado e publicado.

## 7. Piloto e expansão

- Piloto em uma ou duas lojas, ajustes, painel de terminais no ERP.
- Próximas credenciadoras (só muda o adaptador).
- Desligar o Smart TEF/PinPDV das lojas migradas.

## Decisões pendentes

1. **Primeira credenciadora:** a que a base de clientes mais usa. Ela define o adaptador e o credenciamento.
2. **Maquininha de teste:** modelo e Android da máquina que vamos usar no desenvolvimento.
3. **PIX:** pela credenciadora (QR na tela dela) ou pela Hubdex (já integrada no ERP)? Dá para ter os dois por loja.
