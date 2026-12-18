# VF Smart

**VF Smart** (nome de trabalho: tefPoS) é o app Android próprio para maquininhas **Smart POS** (Getnet, Stone, PagBank, Cielo, Rede...), ligado à API do
**ERP Varejo Forte**. Desenvolvido por [varejoforte.com.br](https://varejoforte.com.br), CNPJ 42.282.859/0001-89. Substitui o uso de apps de terceiros (Smart TEF, PinPDV) na loja.

O app faz três coisas:

1. **Cobrança do ERP (TEF na nuvem):** o PDV web ou o ERP cria uma cobrança, o POS recebe, chama o app de pagamento
   da credenciadora e devolve o resultado (aprovada, negada, cancelada). Também recebe estornos e impressões.
2. **Pré-venda com vários pagamentos (delivery):** o pedido é montado no ERP; na entrega, o entregador abre a
   pré-venda no POS e o cliente paga em uma ou mais partes (cartões, PIX, dinheiro). Fechada, a venda vai para a API,
   que confere, finaliza e emite a NFC-e; o POS imprime na hora.
3. **Venda no próprio POS:** catálogo de produtos por seção, com preço e foto, carrinho e pagamento. PIX e cartão
   chamam o app da credenciadora; dinheiro fecha direto. A API devolve a NFC-e e o POS imprime.

## Documentos

| Documento | Conteúdo |
| --- | --- |
| [docs/ETAPAS.md](docs/ETAPAS.md) | Etapas do projeto, em ordem, com o que entrega cada uma |
| [docs/ARQUITETURA.md](docs/ARQUITETURA.md) | Como o app é montado e como conversa com o ERP |
| [docs/API-POS-V1.md](docs/API-POS-V1.md) | Rascunho do contrato da API `/api/pos/v1` no Varejo Forte |
| [docs/COMPARATIVO.md](docs/COMPARATIVO.md) | PinPDV × Smart TEF: o melhor de cada, as falhas e o impacto no ERP |
| [docs/CREDENCIADORAS.md](docs/CREDENCIADORAS.md) | Credenciadoras, maquininhas de teste e ordem de integração |

## Situação

Etapa 0 (planejamento). O código do app começa na etapa 2.
