# 011 — Cidade natal e Mapa das atletas: plano técnico

## Abordagem

Um objeto `naturalidade` na atleta, uma rota pública enxuta para o mapa e, no site, um mapa próprio com Leaflet sobre os contornos dos estados, sem fundo de ruas.

## Decisões técnicas

| Decisão | Alternativa descartada | Motivo |
| --- | --- | --- |
| Lista de municípios do IBGE com coordenadas no próprio site (`public/dados/municipios-br.json`, MIT) | API de geocodificação | Sem custo, sem chave e funciona offline; carrega só nas telas que usam. |
| Leaflet carregado sob demanda | Biblioteca de mapas paga | Gratuito e leve (cerca de 45 KB comprimido). |
| Contornos dos estados simplificados (`estados-br.json`, MIT, 36 KB comprimido) no lugar do OpenStreetMap | Fundo de ruas | Visual com a identidade do Acervo e nenhuma dependência externa. |
| Regiões administrativas do DF com o código IBGE de Brasília e o nome como chave | Só Brasília | Para o IBGE o DF é um município só, mas as atletas nascem em Ceilândia, Taguatinga etc. |
| Rota `GET /atletas/mapa` sem biografia | Reaproveitar a lista completa | Resposta menor e sem dados desnecessários. |

## Modelo de dados

- `Atleta.naturalidade` (`LocalAtleta`): `uf`, `cidade`, `codigoIbge`, `latitude`, `longitude`.

## API

| Método e rota | Quem acessa | Para quê |
| --- | --- | --- |
| `POST`, `PUT /atletas` | ADMIN | Grava a cidade natal |
| `PUT /atletas/me` | ATLETA | Grava a própria cidade natal |
| `GET /atletas/mapa?uf=` | Público | Atletas publicáveis com cidade natal |

## Estratégia de testes

- 2 testes novos para gravar, manter e apagar a cidade natal (176 no total).
- Navegador com API simulada: cascata, envio das coordenadas, filtro SC, popups, mapinha do perfil, DF com 35 opções.

## Ordem de entrega

API (acervo-api#18) antes do site (acervo-front#28, #29, #30).
