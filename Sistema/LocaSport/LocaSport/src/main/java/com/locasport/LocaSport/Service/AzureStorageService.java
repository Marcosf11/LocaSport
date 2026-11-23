
package com.locasport.LocaSport.Service;

import com.azure.storage.blob.BlobClient;
import com.azure.storage.blob.BlobContainerClient;
import com.azure.storage.blob.BlobServiceClient;
import com.azure.storage.blob.BlobServiceClientBuilder;
import com.azure.storage.blob.models.BlobHttpHeaders;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.UUID;

@Service
public class AzureStorageService {

    private final BlobContainerClient containerClient;

    public AzureStorageService(
            @Value("${azure.storage.connection-string}") String connectionString) {

        // Diagnóstico seguro: não exibe a chave de acesso.
        System.out.println("=== VERIFICACAO AZURE STORAGE ===");
        System.out.println("Variavel recebida: " + (connectionString != null));
        System.out.println("Tamanho: " +
                (connectionString == null ? 0 : connectionString.length()));
        System.out.println("Tem AccountName: " +
                (connectionString != null && connectionString.contains("AccountName=")));
        System.out.println("Tem AccountKey: " +
                (connectionString != null && connectionString.contains("AccountKey=")));
        System.out.println("Tem EndpointSuffix: " +
                (connectionString != null && connectionString.contains("EndpointSuffix=")));

        if (connectionString == null || connectionString.isBlank()) {
            throw new IllegalStateException(
                    "A variável AZURE_STORAGE_CONNECTION_STRING não foi configurada.");
        }

        BlobServiceClient blobServiceClient =
                new BlobServiceClientBuilder()
                        .connectionString(connectionString.trim())
                        .buildClient();

        this.containerClient = blobServiceClient
                .getBlobContainerClient("quadras");
    }

    public String enviarImagem(MultipartFile arquivo) throws IOException {

        if (arquivo == null || arquivo.isEmpty()) {
            throw new IllegalArgumentException("Selecione uma imagem.");
        }

        if (arquivo.getSize() > 5 * 1024 * 1024) {
            throw new IllegalArgumentException(
                    "A imagem não pode ultrapassar 5 MB.");
        }

        String tipo = arquivo.getContentType();

        if (tipo == null ||
                !(tipo.equals("image/jpeg") ||
                  tipo.equals("image/png") ||
                  tipo.equals("image/webp"))) {

            throw new IllegalArgumentException(
                    "Formato inválido. Utilize JPG, PNG ou WebP.");
        }

        String extensao = switch (tipo) {
            case "image/jpeg" -> ".jpg";
            case "image/png" -> ".png";
            case "image/webp" -> ".webp";
            default -> throw new IllegalArgumentException(
                    "Formato de imagem não permitido.");
        };

        String nomeArquivo = UUID.randomUUID() + extensao;

        BlobClient blobClient =
                containerClient.getBlobClient(nomeArquivo);

        BlobHttpHeaders headers = new BlobHttpHeaders()
                .setContentType(tipo);

        blobClient.upload(
                arquivo.getInputStream(),
                arquivo.getSize(),
                true
        );

        blobClient.setHttpHeaders(headers);

        return blobClient.getBlobUrl();
    }
}
