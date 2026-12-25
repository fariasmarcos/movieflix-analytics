package com.ada.movieflix.etl;

import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Só existe no perfil "etl". Roda depois que o Spring iniciou, isto é, com as migrações do Flyway já aplicadas. */
@Component
@ConditionalOnProperty(name = "movieflix.etl.executar", havingValue = "true")
class EtlRunner implements ApplicationRunner {

    private final EtlService etl;
    private final Path diretorio;

    EtlRunner(EtlService etl, @Value("${movieflix.etl.diretorio}") Path diretorio) {
        this.etl = etl;
        this.diretorio = diretorio;
    }

    @Override
    public void run(ApplicationArguments args) {
        etl.executar(diretorio);
    }
}
