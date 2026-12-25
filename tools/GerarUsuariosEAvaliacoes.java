import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

/**
 * Gera usuários e avaliações FICTÍCIOS para movies.csv. A semente fixa faz o resultado ser sempre o mesmo.
 * Inclui de propósito algumas linhas sujas, para o ETL ter o que limpar.
 */
public class GerarUsuariosEAvaliacoes {

    static final int USUARIOS = 120;
    static final int AVALIACOES = 2000;
    static final String[] NOMES = {"Ana", "Bruno", "Carla", "Diego", "Elisa", "Fábio", "Gabriela", "Hugo", "Íris",
            "João", "Karina", "Lucas", "Marina", "Nelson", "Olívia", "Paulo", "Rita", "Sérgio", "Teresa", "Vítor"};
    static final String[] SOBRENOMES = {"Almeida", "Barbosa", "Cardoso", "Duarte", "Esteves", "Ferreira", "Gomes",
            "Lima", "Martins", "Nunes", "Oliveira", "Pereira", "Ramos", "Souza", "Teixeira"};
    // Repetir o país aumenta o peso dele no sorteio.
    static final String[] PAISES = {"Brasil", "Brasil", "Brasil", "Brasil", "Brasil", "Estados Unidos", "Estados Unidos",
            "Portugal", "Portugal", "Argentina", "Argentina", "México", "Espanha", "França", "Japão"};

    public static void main(String[] args) throws Exception {
        Random sorteio = new Random(1751);
        int filmes = Files.readAllLines(Path.of("datalake/raw/movies.csv")).size() - 1;

        List<String> usuarios = new ArrayList<>(List.of("id,nome,data_nascimento,pais"));
        for (int id = 1; id <= USUARIOS; id++) {
            LocalDate nascimento = LocalDate.of(1950, 1, 1).plusDays(sorteio.nextInt(365 * 61));
            String pais = PAISES[sorteio.nextInt(PAISES.length)];
            if (id % 25 == 0) pais = " " + pais.toUpperCase() + " "; // o ETL padroniza
            usuarios.add(id + "," + NOMES[sorteio.nextInt(NOMES.length)] + " "
                    + SOBRENOMES[sorteio.nextInt(SOBRENOMES.length)] + "," + nascimento + "," + pais);
        }
        usuarios.add("121,Usuário Sem País,1990-05-10,");
        usuarios.add("122,Usuário Do Futuro,2090-01-01,Brasil");
        usuarios.add("123,Usuário Data Inválida,31/12/1990,Brasil");

        // Cada filme tem popularidade e qualidade próprias; todos os pares usuário-filme são distintos.
        double[] popularidade = sorteio.doubles(filmes, 0.08, 1.0).toArray();
        double[] qualidade = sorteio.doubles(filmes, 2.6, 4.7).toArray();
        List<int[]> pares = new ArrayList<>();
        for (int u = 1; u <= USUARIOS; u++) for (int f = 1; f <= filmes; f++) pares.add(new int[]{u, f});
        Collections.shuffle(pares, sorteio);
        double total = IntStream.range(0, filmes).mapToDouble(i -> popularidade[i]).sum() * USUARIOS;

        List<String> avaliacoes = new ArrayList<>(List.of("id,usuario_id,filme_id,nota,avaliado_em"));
        LocalDateTime inicio = LocalDateTime.of(2025, 1, 1, 0, 0);
        for (int[] par : pares) {
            if (avaliacoes.size() > AVALIACOES) break;
            if (sorteio.nextDouble() > popularidade[par[1] - 1] * AVALIACOES * 1.05 / total) continue;
            long nota = Math.clamp(Math.round(qualidade[par[1] - 1] + sorteio.nextGaussian() * 0.9), 1, 5);
            avaliacoes.add(avaliacoes.size() + "," + par[0] + "," + par[1] + "," + nota + ","
                    + inicio.plusMinutes(sorteio.nextInt(700 * 24 * 60)) + ":00");
        }
        int id = avaliacoes.size();
        avaliacoes.add(id++ + ",1,1,9,2026-01-10T10:00:00");             // nota fora da escala
        avaliacoes.add(id++ + ",2,1,,2026-01-10T10:00:00");              // sem nota
        avaliacoes.add(id++ + ",9999,1,4,2026-01-10T10:00:00");          // usuário inexistente
        avaliacoes.add(id++ + ",3,9999,4,2026-01-10T10:00:00");          // filme inexistente
        avaliacoes.add(id++ + ",4,1,4,ontem");                           // data inválida
        String[] repetida = avaliacoes.get(1).split(",");
        avaliacoes.add(id + "," + repetida[1] + "," + repetida[2] + ",1,2026-01-10T10:00:00"); // par repetido

        Files.writeString(Path.of("datalake/raw/users.csv"), String.join("\n", usuarios) + "\n");
        Files.writeString(Path.of("datalake/raw/ratings.csv"), String.join("\n", avaliacoes) + "\n");
        System.out.println("Usuários: " + (usuarios.size() - 1) + " | avaliações: " + (avaliacoes.size() - 1));
    }
}
