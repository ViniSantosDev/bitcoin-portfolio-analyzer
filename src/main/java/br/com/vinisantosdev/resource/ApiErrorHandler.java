package br.com.vinisantosdev.resource;

import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class ApiErrorHandler {
    public record Erro(String codigo, String mensagem) {}

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Erro> inexistente(NoResourceFoundException e) {
        return ResponseEntity.status(404).body(new Erro("RECURSO_NAO_ENCONTRADO", "Recurso não encontrado."));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Erro> metodo(HttpRequestMethodNotSupportedException e) {
        return ResponseEntity.status(405).body(new Erro("METODO_NAO_PERMITIDO", "Método não permitido para este recurso."));
    }

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<Erro> api(ApiException e) {
        return ResponseEntity.status(e.getStatus()).body(new Erro(e.getCodigo(), e.getMessage()));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Erro> tamanho(MaxUploadSizeExceededException e) {
        return ResponseEntity.status(413).body(new Erro("UPLOAD_MUITO_GRANDE", "Limite de upload excedido."));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<Erro> formato(HttpMediaTypeNotSupportedException e) {
        return ResponseEntity.status(415).body(new Erro("FORMATO_NAO_SUPORTADO", "Formato de requisição não suportado."));
    }

    @ExceptionHandler({MultipartException.class, MissingServletRequestPartException.class,
            MissingServletRequestParameterException.class, MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class})
    public ResponseEntity<Erro> invalido(Exception e) {
        return ResponseEntity.badRequest().body(new Erro("REQUISICAO_INVALIDA", "Confira os campos e os arquivos enviados."));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Erro> inesperado(Exception e) {
        return ResponseEntity.internalServerError().body(new Erro("ERRO_INTERNO", "Não foi possível concluir a operação."));
    }
}
