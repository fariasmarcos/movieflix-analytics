-- Consultas analíticas do MovieFlix. Para executar:
--   docker compose exec db psql -U movieflix -f /sql/consultas.sql

\echo '1. Quais os 5 filmes mais populares? (mais avaliados)'
SELECT titulo, genero, total_avaliacoes, nota_media
FROM mart.desempenho_filmes
ORDER BY total_avaliacoes DESC, nota_media DESC NULLS LAST, titulo
LIMIT 5;

\echo '2. Qual genero tem a melhor avaliacao media? (minimo de 10 avaliacoes)'
SELECT genero, nota_media, total_avaliacoes
FROM mart.desempenho_generos
WHERE total_avaliacoes >= 10
ORDER BY nota_media DESC, total_avaliacoes DESC;

\echo '3. Qual pais assiste mais filmes? (avaliacoes como aproximacao)'
SELECT pais, total_avaliacoes, usuarios
FROM mart.avaliacoes_por_pais
ORDER BY total_avaliacoes DESC, pais;

\echo '4. Os 3 melhores filmes de cada genero (minimo de 10 avaliacoes)'
SELECT genero, posicao, titulo, nota_media, total_avaliacoes
FROM mart.top10_filmes_por_genero
WHERE posicao <= 3
ORDER BY genero, posicao;

\echo '5. Nota media por faixa etaria'
SELECT faixa_etaria, nota_media, total_avaliacoes, usuarios
FROM mart.nota_media_por_faixa_etaria
ORDER BY CASE faixa_etaria WHEN 'Até 17' THEN 0 ELSE 1 END, faixa_etaria;

\echo '6. Historico de cargas do ETL'
SELECT arquivo, status, linhas_lidas, linhas_inseridas, linhas_ignoradas, linhas_rejeitadas, finalizado_em
FROM dw.cargas_etl
ORDER BY id DESC
LIMIT 6;
