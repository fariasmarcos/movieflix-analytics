-- DATA MART: visões de negócio, sempre atualizadas porque leem o schema dw na hora da consulta.
CREATE SCHEMA IF NOT EXISTS mart;

-- Base comum: quantidade e média de notas por filme.
CREATE VIEW mart.desempenho_filmes AS
SELECT f.id AS filme_id, f.titulo, f.genero, f.ano,
       COUNT(a.id)           AS total_avaliacoes,
       ROUND(AVG(a.nota), 2) AS nota_media
FROM dw.filmes f
LEFT JOIN dw.avaliacoes a ON a.filme_id = f.id
GROUP BY f.id;

-- Top 10 por gênero. O mínimo de 10 avaliações impede que uma única nota 5 lidere o ranking.
CREATE VIEW mart.top10_filmes_por_genero AS
SELECT genero, posicao, filme_id, titulo, ano, nota_media, total_avaliacoes
FROM (
    SELECT d.*,
           ROW_NUMBER() OVER (PARTITION BY genero
                              ORDER BY nota_media DESC, total_avaliacoes DESC, titulo, filme_id) AS posicao
    FROM mart.desempenho_filmes d
    WHERE total_avaliacoes >= 10
) ranking
WHERE posicao <= 10;

-- Nota média pela idade atual do usuário.
CREATE VIEW mart.nota_media_por_faixa_etaria AS
SELECT faixa_etaria,
       COUNT(DISTINCT usuario_id) AS usuarios,
       COUNT(*)                   AS total_avaliacoes,
       ROUND(AVG(nota), 2)        AS nota_media
FROM (
    SELECT a.usuario_id, a.nota,
           CASE WHEN idade < 18 THEN 'Até 17'
                WHEN idade < 25 THEN '18 a 24'
                WHEN idade < 35 THEN '25 a 34'
                WHEN idade < 45 THEN '35 a 44'
                WHEN idade < 60 THEN '45 a 59'
                ELSE '60 ou mais' END AS faixa_etaria
    FROM dw.avaliacoes a
    JOIN (SELECT id, EXTRACT(YEAR FROM age(CURRENT_DATE, data_nascimento)) AS idade FROM dw.usuarios) u
      ON u.id = a.usuario_id
) base
GROUP BY faixa_etaria;

-- País do usuário que avaliou, não do filme.
CREATE VIEW mart.avaliacoes_por_pais AS
SELECT u.pais,
       COUNT(DISTINCT u.id)  AS usuarios,
       COUNT(*)              AS total_avaliacoes,
       ROUND(AVG(a.nota), 2) AS nota_media
FROM dw.avaliacoes a
JOIN dw.usuarios u ON u.id = a.usuario_id
GROUP BY u.pais;

-- Média de todas as notas do gênero (cada avaliação tem o mesmo peso).
CREATE VIEW mart.desempenho_generos AS
SELECT f.genero,
       COUNT(DISTINCT f.id)  AS filmes_avaliados,
       COUNT(*)              AS total_avaliacoes,
       ROUND(AVG(a.nota), 2) AS nota_media
FROM dw.avaliacoes a
JOIN dw.filmes f ON f.id = a.filme_id
GROUP BY f.genero;
