package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.model.Arena;
import com.locasport.LocaSport.model.Usuario;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class Autorizacao {
    private Autorizacao() {}

    public static boolean global(Usuario usuario) {
        return usuario != null && usuario.getId() != null && "SuperAdmin".equalsIgnoreCase(usuario.getPerfil());
    }

    public static boolean painel(Usuario usuario) {
        return global(usuario) || usuario != null && usuario.getId() != null
                && "Administrador".equalsIgnoreCase(usuario.getPerfil());
    }

    public static boolean gerencia(Usuario usuario, Arena arena) {
        return arena != null && painel(usuario) && (global(usuario) || arena.getAdministrador() != null
                && usuario.getId().equals(arena.getAdministrador().getId()));
    }

    public static Usuario exigirGlobal(Usuario usuario) {
        if (!global(usuario)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return usuario;
    }
}
