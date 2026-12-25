import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;

/**
 * Busca filmes na OMDb e grava datalake/raw/movies.csv como a API devolve (sem tratar).
 * A chave vem da variável OMDB_API_KEY. Ela vai na URL (exigência da OMDb),
 * por isso nenhuma mensagem deste programa mostra a URL nem o texto das exceções.
 */
public class GerarMovies {

    static final int MINIMO_POR_GENERO = 10;
    static final int MAXIMO_POR_GENERO = 15;
    static final List<String> GENEROS = List.of("Action", "Animation", "Comedy", "Crime", "Drama", "Horror");

    static final String CANDIDATOS = """
            The Dark Knight|2008
            Mad Max: Fury Road|2015
            Gladiator|2000
            Die Hard|1988
            The Matrix|1999
            Terminator 2: Judgment Day|1991
            John Wick|2014
            Seven Samurai|1954|tt0047478
            Crouching Tiger, Hidden Dragon|2000|tt0190332
            Black Panther|2018
            Top Gun: Maverick|2022
            RRR|2022
            Kill Bill: Vol. 1|2003
            Spirited Away|2001|tt0245429
            Toy Story|1995
            The Lion King|1994
            Finding Nemo|2003
            WALL·E|2008
            Up|2009
            Coco|2017
            Shrek|2001
            Princess Mononoke|1997
            My Neighbor Totoro|1988|tt0096283
            Ratatouille|2007
            Spider-Man: Into the Spider-Verse|2018
            Inside Out|2015
            Persepolis|2007|tt0808417
            Boy & the World|2013|tt3183630
            The Grand Budapest Hotel|2014
            Groundhog Day|1993
            Some Like It Hot|1959
            The Big Lebowski|1998
            Superbad|2007
            Little Miss Sunshine|2006
            Mean Girls|2004
            Life Is Beautiful|1997
            The Intouchables|2011
            Bridesmaids|2011
            The Hangover|2009
            Ferris Bueller's Day Off|1986
            Airplane!|1980
            Amélie|2001|tt0211915
            Wild Tales|2014
            The Godfather|1972
            Pulp Fiction|1994
            City of God|2002|tt0317248
            Se7en|1995|tt0114369
            The Silence of the Lambs|1991
            The Usual Suspects|1995
            Memories of Murder|2003
            Reservoir Dogs|1992
            Joker|2019
            12 Angry Men|1957
            Fargo|1996
            Taxi Driver|1976
            No Country for Old Men|2007
            Scarface|1983
            Knives Out|2019
            Central Station|1998
            The Shawshank Redemption|1994
            Parasite|2019
            Whiplash|2014
            Fight Club|1999
            Moonlight|2016
            The Secret in Their Eyes|2009|tt1305806
            Roma|2018
            In the Mood for Love|2000|tt0118694
            Good Will Hunting|1997|tt0119217
            The Second Mother|2015
            Bacurau|2019|tt2762506
            Cinema Paradiso|1988|tt0095765
            Her|2013|tt1798709
            Titanic|1997
            Casablanca|1942|tt0034583
            Anatomy of a Fall|2023|tt17009710
            The Shining|1980
            Get Out|2017
            Hereditary|2018
            The Exorcist|1973
            Psycho|1960
            Halloween|1978
            The Conjuring|2013
            A Nightmare on Elm Street|1984
            The Babadook|2014
            It Follows|2014|tt3235888
            The Thing|1982
            Rosemary's Baby|1968
            The Witch|2015|tt4263482
            Scream|1996
            The Ring|2002
            Midsommar|2019
            REC|2007
            The Blair Witch Project|1999
            Evil Dead II|1987
            Poltergeist|1982
            The Texas Chain Saw Massacre|1974
            """;

    public static void main(String[] args) throws Exception {
        String chave = System.getenv("OMDB_API_KEY");
        if (chave == null || chave.isBlank()) {
            System.err.println("Defina OMDB_API_KEY (veja .env.example).");
            System.exit(1);
        }
        Map<String, Integer> porGenero = new TreeMap<>();
        Set<String> vistos = new HashSet<>();
        List<String> linhas = new ArrayList<>();
        linhas.add("id,imdb_id,title,year,genre,country,director,runtime,imdb_rating");

        try (HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
             ExecutorService tarefas = Executors.newFixedThreadPool(6)) {
            List<String> candidatos = CANDIDATOS.lines().toList();
            List<Future<Element>> buscas = candidatos.stream()
                    .map(c -> tarefas.submit(() -> buscar(http, chave.trim(), c.split("\\|")))).toList();
            for (int i = 0; i < candidatos.size(); i++) {
                String candidato = candidatos.get(i);
                Element filme = buscas.get(i).get();
                if (filme == null) continue;
                String genero = filme.getAttribute("genre").split(",")[0].trim();
                if (!GENEROS.contains(genero)) {
                    System.out.println("Fora do recorte: " + candidato + " -> " + genero + " " + filme.getAttribute("year"));
                    continue;
                }
                if (porGenero.getOrDefault(genero, 0) >= MAXIMO_POR_GENERO || !vistos.add(filme.getAttribute("imdbID"))) continue;
                porGenero.merge(genero, 1, Integer::sum);
                linhas.add(String.join(",", String.valueOf(linhas.size()), csv(filme, "imdbID"), csv(filme, "title"),
                        csv(filme, "year"), csv(filme, "genre"), csv(filme, "country"), csv(filme, "director"),
                        csv(filme, "runtime"), csv(filme, "imdbRating")));
            }
        }
        System.out.println("Filmes: " + (linhas.size() - 1) + " " + porGenero);
        for (String g : GENEROS) {
            if (porGenero.getOrDefault(g, 0) < MINIMO_POR_GENERO) {
                System.err.println("Menos de " + MINIMO_POR_GENERO + " filmes em " + g + ": arquivo não gravado.");
                System.exit(1);
            }
        }
        Files.writeString(Path.of("datalake/raw/movies.csv"), String.join("\n", linhas) + "\n");
    }

    /** Candidato: título, ano e, quando o título é ambíguo, o código IMDb. */
    static Element buscar(HttpClient http, String chave, String[] candidato) {
        String titulo = candidato[0];
        try {
            String filtro = candidato.length > 2 ? "&i=" + candidato[2]
                    : "&t=" + URLEncoder.encode(titulo, StandardCharsets.UTF_8) + "&y=" + candidato[1];
            URI uri = URI.create("https://www.omdbapi.com/?r=xml&type=movie" + filtro + "&apikey=" + chave);
            HttpResponse<byte[]> resposta = http.send(
                    HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(15)).build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            if (resposta.statusCode() != 200) {
                System.err.println("OMDb respondeu HTTP " + resposta.statusCode() + " para " + titulo);
                if (resposta.statusCode() == 401) System.exit(1);
                return null;
            }
            Element raiz = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                    .parse(new ByteArrayInputStream(resposta.body())).getDocumentElement();
            if (raiz.getElementsByTagName("movie").getLength() == 0) {
                System.out.println("Não encontrado: " + titulo);
                return null;
            }
            return (Element) raiz.getElementsByTagName("movie").item(0);
        } catch (Exception e) {
            System.err.println("Falha ao buscar " + titulo + ": " + e.getClass().getSimpleName());
            return null;
        }
    }

    static String csv(Element filme, String atributo) {
        String v = filme.getAttribute(atributo);
        return v.contains(",") || v.contains("\"") ? "\"" + v.replace("\"", "\"\"") + "\"" : v;
    }
}
