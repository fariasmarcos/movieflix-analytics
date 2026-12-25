package com.ada.movieflix;

import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class UsuarioController {

    /** Sem a data de nascimento: a tela não precisa desse dado pessoal. */
    public record UsuarioResposta(Long id, String nome, String pais) {}

    private final UsuarioRepository usuarios;

    public UsuarioController(UsuarioRepository usuarios) {
        this.usuarios = usuarios;
    }

    @GetMapping("/usuarios")
    public List<UsuarioResposta> listar() {
        return usuarios.findAll(Sort.by("id")).stream()
                .map(u -> new UsuarioResposta(u.getId(), u.getNome(), u.getPais()))
                .toList();
    }
}
