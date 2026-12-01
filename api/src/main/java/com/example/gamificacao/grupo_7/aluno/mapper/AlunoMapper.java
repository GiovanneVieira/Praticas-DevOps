package com.example.gamificacao.grupo_7.aluno.mapper;

import com.example.gamificacao.grupo_7.aluno.Aluno;
import com.example.gamificacao.grupo_7.aluno.model.RA;
import com.example.gamificacao.grupo_7.aluno.dto.AlunoResponseDTO;
import com.example.gamificacao.grupo_7.aluno.dto.AlunoRequestDTO;
import com.example.gamificacao.grupo_7.shared.Plano;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;


@Component
@RequiredArgsConstructor
public class AlunoMapper {

    private final PasswordEncoder passwordEncoder;

    /**
     * A senha nunca e persistida em texto puro: e hasheada com BCrypt aqui,
     * na montagem da entidade (o login compara com passwordEncoder.matches).
     * O RA tambem e gerado aqui pelo construtor padrao de RA (ano + sorteio).
     */
    public Aluno toEntity(AlunoRequestDTO requestDTO){
        return Aluno.builder()
                .plano(Plano.BASICO)
                .papel(com.example.gamificacao.grupo_7.shared.Papel.ALUNO)
                .name(requestDTO.name())
                .moedas(0)
                .email(requestDTO.email())
                .password(this.passwordEncoder.encode(requestDTO.password()))
                .ra(new RA())
                .build();
    }

    public AlunoRequestDTO toRequestDTO(Aluno aluno){
        return new AlunoRequestDTO(
                aluno.getName(),
                aluno.getEmail(),
                aluno.getPassword()
        );
    }

    public AlunoResponseDTO toResponseDTO(Aluno aluno){
        return new AlunoResponseDTO(
                aluno.getId(),
                aluno.getName(),
                aluno.getRa() != null ? aluno.getRa().getRa() : null,
                aluno.getPlano(),
                aluno.getMoedas(),
                aluno.getCursosConcluidos(),
                null,
                aluno.getPapel()
        );
    }



}
