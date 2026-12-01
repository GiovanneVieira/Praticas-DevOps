package com.example.gamificacao.grupo_7.aluno.service;

import com.example.gamificacao.grupo_7.aluno.AlunoRepository;
import com.example.gamificacao.grupo_7.aluno.mapper.AlunoMapper;
import com.example.gamificacao.grupo_7.aluno.dto.AlunoRequestDTO;
import com.example.gamificacao.grupo_7.shared.Papel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Garante que exista um administrador (RBAC). Cria na primeira subida quando
 * ADMIN_EMAIL/ADMIN_PASSWORD estao definidos e nao ha usuario com esse e-mail;
 * nunca sobrescreve a senha de um usuario existente. Senha fraca e recusada
 * para nao deixar um admin "admin/admin" por padrao.
 */
@Slf4j
@Component
public class AdminInitializer implements ApplicationRunner {

    private final AlunoRepository alunoRepository;
    private final AlunoMapper alunoMapper;
    private final String email;
    private final String senha;

    public AdminInitializer(
            AlunoRepository alunoRepository,
            AlunoMapper alunoMapper,
            @Value("${app.admin.email:}") String email,
            @Value("${app.admin.password:}") String senha
    ){
        this.alunoRepository = alunoRepository;
        this.alunoMapper = alunoMapper;
        this.email = email == null ? "" : email.trim();
        this.senha = senha == null ? "" : senha;
    }

    @Override
    public void run(ApplicationArguments args){
        if (this.email.isBlank()){
            log.info("ADMIN_EMAIL nao definido: nenhum administrador criado");
            return;
        }
        if (this.senha.length() < 12){
            throw new IllegalStateException("ADMIN_PASSWORD precisa ter ao menos 12 caracteres");
        }
        if (this.alunoRepository.existsByEmail(this.email)){
            return;
        }
        var admin = this.alunoMapper.toEntity(new AlunoRequestDTO("Administrador", this.email, this.senha));
        admin.setPapel(Papel.ADMIN);
        this.alunoRepository.save(admin);
        log.info("Administrador {} criado", this.email);
    }
}
