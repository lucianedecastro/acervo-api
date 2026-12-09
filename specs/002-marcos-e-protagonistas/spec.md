# 002 — Marcos e Protagonistas: especificação

- **Status:** entregue (primeira versão como "Pioneiras" em 04/12/2026; renomeada em 09/12/2026)
- **Responsável pelo produto:** Luciane de Castro
- **Agente:** Claude (Anthropic)

## Contexto e problema

O Acervo precisava contar a história da mulher no esporte brasileiro ao longo do tempo, com fatos verificáveis, sem transformar isso numa disputa de "quem foi a primeira". A primeira versão se chamou Pioneiras. Depois, para o Acervo não entrar na disputa nacional pela palavra "pioneira", a seção virou **Marcos** (a linha do tempo) e a marcação das atletas virou **Protagonistas**.

## Histórias de usuária

- Como **pesquisadora**, quero uma linha do tempo de marcos com fonte, para citar fatos verificáveis.
- Como **visitante**, quero ver na página inicial algumas atletas em destaque, sem ranking entre elas.
- Como **curadora**, quero cadastrar marcos como rascunho, revisar e só depois publicar.
- Como **curadora**, quero marcar ou desmarcar uma atleta como Protagonista direto da lista.

## Requisitos funcionais

- **RF-01.** Um marco tem atleta (obrigatória), ano, data por extenso opcional, título, descrição, fonte com link, imagem opcional e itens do acervo ligados.
- **RF-02.** A lista pública de marcos é cronológica e filtrável por modalidade e por atleta.
- **RF-03.** O detalhe do marco mostra o contexto, a fonte e os itens públicos que o documentam.
- **RF-04.** A atleta tem uma marcação Protagonista, independente da categoria, que alimenta uma seção na Home e a página `/protagonistas`.
- **RF-05.** O admin filtra atletas por Protagonista e marca na hora, direto da lista.
- **RF-06.** Links antigos (`/pioneiras`, `/pioneiras/:id`) redirecionam para `/marcos`.

## Regras de negócio

- **RN-01.** Só marcos publicados de atletas publicáveis aparecem no público.
- **RN-02.** A linha do tempo não tem ranking: nenhum marco é maior que outro, todos os cartões têm o mesmo tamanho.
- **RN-03.** Sem protagonistas marcadas, a seção da Home não aparece.
- **RN-04.** Os textos do site não usam "pioneira" nem "pioneirismo".

## Critérios de aceite

- **CA-01.** Dado um marco em rascunho, quando uma visitante abre `/marcos`, então ele não aparece.
- **CA-02.** Dada uma visitante com o link antigo `/pioneiras/123`, quando ela abre, então chega em `/marcos/123` (robôs recebem 301).
- **CA-03.** Dada a renomeação, quando o site antigo chama `/pioneiras` na API, então continua funcionando.

## Fora do escopo

- Migrar os dados ou renomear rotas e campos da API (custaria migração sem ganho para quem usa o site).

## Princípios da constituição envolvidos

- Artigo 2 (sem ranking, sem "pioneira") e Artigo 7 (não quebrar links nem o site antigo).
