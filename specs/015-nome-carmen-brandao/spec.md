# 015 — Novo nome: Acervo Carmen Brandão: especificação

- **Status:** entregue em 07/12/2026
- **Responsável pelo produto:** Luciane de Castro
- **Agente:** Claude (Anthropic)

## Contexto e problema

O Acervo homenageia a atleta que nas revistas de 1916 aparecia como Carmen Lydia, cujo nome era Maria Carmen Brandão. A pedido da família, o Acervo passou a se chamar **Acervo "Carmen Brandão" da Mulher Brasileira no Esporte**, com o monograma CB no lugar de CL. O nome aparecia em dezenas de lugares: site, e-mails, relatórios, cobranças, documentos jurídicos, imagens e marca d'água.

## Histórias de usuária

- Como **família da homenageada**, quero que o Acervo use o nome que pedimos.
- Como **visitante** com um link antigo da homenagem, quero chegar à página nova.
- Como **pesquisadora**, quero continuar encontrando "Carmen Lydia" nas citações e fontes de época.

## Requisitos funcionais

- **RF-01.** O nome novo aparece no site, nos e-mails, nos relatórios, na cobrança, na documentação da API, nos modelos de contrato e de anuência e no SEO.
- **RF-02.** Logo, ícones, imagem de compartilhamento e marca d'água com o monograma CB.
- **RF-03.** A página de homenagem passa a `/carmen-brandao`, com redirecionamento 301 de `/carmen-lydia`.
- **RF-04.** Uma abertura apresenta Carmen Brandão na primeira visita à Home, uma vez por navegador.

## Regras de negócio

- **RN-01.** Citações, legendas de época e fontes continuam com "Carmen Lydia", que é o nome registrado nelas.
- **RN-02.** O prefixo do hash do selo (`acervo-carmen-lydia:selo:v1`) não muda, para os selos já gravados continuarem verificáveis.
- **RN-03.** O texto jurídico dos modelos não muda, só o nome.

## Critérios de aceite

- **CA-01.** Dado o link `/carmen-lydia`, então a visitante chega a `/carmen-brandao` (robôs recebem 301).
- **CA-02.** Dado um selo gravado antes da mudança, quando alguém recalcula o hash pela fórmula pública, então o resultado confere.
- **CA-03.** Dada a abertura já vista, quando a visitante volta à Home, então ela não aparece de novo; robôs nunca a veem.
- **CA-04.** Dada uma foto clara (uniforme branco), então a marca d'água CB continua visível.

## Fora do escopo

- Trocar o nome em dados antigos do banco (procedência, crédito, curador), que fica para um ajuste de dados separado.

## Princípios da constituição envolvidos

- Artigo 7 (links e selos antigos continuam valendo) e Artigo 9 (abertura acessível, sem animação para quem pede menos movimento).
