/*
 * Copyright (C) 2026 Philip Helger (www.helger.com)
 * philip[at]helger[dot]com
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.helger.xmlperm.api;

import java.nio.file.Path;
import java.util.function.Consumer;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.annotation.style.IsSPIInterface;
import com.helger.collection.commons.ICommonsList;

/**
 * Loads the codes of a code list file in a certain format, e.g. genericode. Implementations are
 * found via {@link java.util.ServiceLoader} and used by the <code>enumeration</code> mutator.
 *
 * @author Philip Helger
 */
@IsSPIInterface
public interface ICodeListLoaderSpi
{
  /**
   * @return The format name, which is also the key of the <code>enumeration</code> mutator, e.g.
   *         <code>genericode</code>. Never <code>null</code> nor empty.
   */
  @NonNull
  @Nonempty
  String getFormat ();

  /**
   * Load the codes of a code list.
   *
   * @param aFile
   *        The code list file. Exists and is readable. May not be <code>null</code>.
   * @param sColumn
   *        The column with the codes, <code>null</code> for the default column of the format (e.g.
   *        the first key column).
   * @param aErrorHandler
   *        Receives the error text if the file cannot be read. May not be <code>null</code>.
   * @return The codes in file order, or <code>null</code> if an error was reported.
   */
  @Nullable
  ICommonsList <String> loadCodes (@NonNull Path aFile, @Nullable String sColumn, @NonNull Consumer <String> aErrorHandler);
}
