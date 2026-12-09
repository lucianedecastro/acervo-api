# 010 — Atualizar o endereço do perfil sem quebrar links: especificação

- **Status:** entregue em 05/12/2026
- **Responsável pelo produto:** Luciane de Castro
- **Agente:** Claude (Anthropic)

## Contexto e problema

O nome de uma atleta foi corrigido ("Patrícia Medado" para "Patrícia Medrado"), mas o endereço do perfil continuou `/atleta/patricia-medado`. Por regra, editar o nome não muda o endereço, para não quebrar links já compartilhados. Faltava uma forma explícita e segura de atualizar.

## Histórias de usuária

- Como **curadora**, quero atualizar o endereço público de uma atleta a partir do nome corrigido.
- Como **visitante** com um link antigo, quero chegar ao perfil certo.

## Requisitos funcionais

- **RF-01.** A curadoria refaz o endereço a partir do nome salvo, com um botão que só aparece quando o nome gera um endereço diferente.
- **RF-02.** O endereço anterior é guardado e continua funcionando.
- **RF-03.** Um endereço antigo leva ao perfil atual: a SPA redireciona e robôs recebem 301.

## Regras de negócio

- **RN-01.** Editar o nome nunca muda o endereço sozinho; a troca é uma ação explícita.
- **RN-02.** Endereços atuais e antigos de outras atletas contam como ocupados.

## Critérios de aceite

- **CA-01.** Dado o endereço antigo, quando alguém abre o perfil, então vê o perfil e a barra de endereço mostra o atual.
- **CA-02.** Dado o Googlebot no endereço antigo, então recebe 301 para o atual.
- **CA-03.** Dada uma atleta cujo endereço antigo é `maria-silva`, quando outra atleta chamada Maria Silva é cadastrada, então recebe um endereço diferente.

## Princípios da constituição envolvidos

- Artigo 7 (links públicos não morrem).
