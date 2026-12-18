# Credenciadoras e maquininhas

Prioridade definida pelo Nei (2026-12-18): **Rede, Stone, Cielo, Sipag, Getnet** e, se der, **InfinitePay**.
Maquininhas de teste disponíveis: **L400, DX8000, P2 e P2 A11**.

## Quem roda em qual maquininha de teste

Pela lista de homologação da PinPDV (docs.multipluscard.com.br, "Adquirentes e Terminais"), que mostra onde cada
credenciadora aceita app de terceiro:

| Credenciadora | L400 (Positivo) | DX8000 (Ingenico) | P2 (Tectoy) | P2 A11 | Forma de integração (a confirmar no credenciamento) |
| --- | :-: | :-: | :-: | :-: | --- |
| Stone | ✅ | | ✅ | ✅ | Deeplink (programa de parceiros Stone) |
| Rede | ✅ | | | | A levantar com a Rede |
| Cielo | ✅ | ✅ | | | Deeplink (o SDK LIO foi descontinuado) |
| Getnet | | ✅ | ✅ | | Deeplink |
| Sipag (Sicoob) | | ✅ | ✅ | | A levantar com o Sicoob |
| InfinitePay | — | — | — | — | Não aceita app de terceiro na maquininha. Dá pelo **celular**: deeplink do app InfinitePay (Checkout Tap, `infinitepaydash://infinitetap-app`, retorno com NSU, autorização e bandeira). Sem impressora. |

Ou seja: com as 4 máquinas de teste dá para desenvolver todas as cinco credenciadoras.

## Ordem sugerida

1. **Stone**: roda em 3 das 4 maquininhas de teste e tem deeplink documentado; serve de base para o desenho dos adaptadores.
2. **Rede** (L400).
3. **Cielo** (L400, DX8000).
4. **Getnet** (DX8000, P2).
5. **Sipag** (DX8000, P2).
6. **InfinitePay** no celular, como flavor `infinitepay` sem impressão (o cupom vai por link/WhatsApp).

Se a base de clientes pedir a Rede primeiro, a ordem 1 e 2 se inverte sem mudar o resto: o núcleo do app não depende disso.

## O que pedir a cada credenciadora

- Cadastro como parceiro/desenvolvedor e acesso à documentação do deeplink ou SDK do Smart POS.
- Maquininha (ou perfil) de desenvolvimento e cartões de teste.
- SDK de impressora do modelo, se não vier junto.
- Regras para publicar na loja de apps dela (assinatura, manifest, homologação).
- Estorno de PIX pela integração: sim ou não.

## PIX

Decidido pelo Nei: **PIX pela credenciadora**, com a **Hubdex como opção** por loja (o ERP já tem `/pix` da Hubdex
para o PDV Windows; no POS o QR aparece na tela do próprio app).
