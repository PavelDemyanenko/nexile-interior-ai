package com.designgen.infrastructure.storage;

import java.io.InputStream;

/** Интерфейс для сервиса хранения файлов */
public interface StorageService {

  /** Загрузить файл */
  void upload(String path, byte[] content, String contentType);

  /** Загрузить файл из потока */
  void upload(String path, InputStream content, long size, String contentType);

  /** Скачать файл */
  byte[] download(String path);

  /** Скачать файл как поток. Caller обязан закрыть возвращённый InputStream. */
  InputStream downloadStream(String path);

  /** Скачать файл как поток с гарантированным закрытием ресурса через callback. */
  default <T> T downloadStreamAndProcess(String path, java.util.function.Function<InputStream, T> processor) {
    try (InputStream stream = downloadStream(path)) {
      return processor.apply(stream);
    } catch (java.io.IOException e) {
      throw new RuntimeException("Failed to process stream for: " + path, e);
    }
  }

  /** Удалить файл */
  void delete(String path);

  /** Проверить существование файла */
  boolean exists(String path);

  /** Получить URL файла */
  String getUrl(String path);

  /** Получить URL файла с сроком действия */
  String getUrl(String path, long expirationSeconds);
}
