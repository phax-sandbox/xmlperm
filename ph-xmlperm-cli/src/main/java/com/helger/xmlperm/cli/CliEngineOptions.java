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
package com.helger.xmlperm.cli;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.NonNull;

import com.helger.xmlperm.core.XmlPermSettings;

import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParameterException;

/**
 * The options that control which documents are created.
 *
 * @author Philip Helger
 */
final class CliEngineOptions
{
  /** The seed for random values. */
  @Option (names = "--seed",
           paramLabel = "NUMBER",
           description = "The seed for random values. Overrides the seed of the document declaration (default: the seed of the document declaration, else " +
                         XmlPermSettings.DEFAULT_SEED +
                         "). The same seed creates the same documents.")
  Long m_aSeed;

  /** <code>true</code> for combine mode. */
  @Option (names = "--combine",
           description = "Create the cartesian product of the variants of all declarations, instead of one document per variant.")
  boolean m_bCombine = XmlPermSettings.DEFAULT_COMBINE;

  /** The maximum number of documents in combine mode. */
  @Option (names = "--max-combinations",
           paramLabel = "NUMBER",
           description = "The maximum number of documents per input in combine mode (default: ${DEFAULT-VALUE}).")
  long m_nMaxCombinations = XmlPermSettings.DEFAULT_MAX_COMBINATIONS;

  /** Further folders from which declarations may read files. */
  @Option (names = "--resource-dir",
           paramLabel = "DIR",
           description = "A further folder from which declarations may read files, e.g. code lists (besides the folder of each input). May be repeated.")
  List <File> m_aResourceDirs = new ArrayList <> ();

  /** Constructor. Called by picocli. */
  CliEngineOptions ()
  {}

  /**
   * Create the engine settings from these options.
   *
   * @param aSpec
   *        The command, for usage errors. May not be <code>null</code>.
   * @return New settings. Never <code>null</code>.
   * @throws ParameterException
   *         if an option value is invalid
   */
  @NonNull
  XmlPermSettings createSettings (@NonNull final CommandSpec aSpec)
  {
    if (m_nMaxCombinations <= 0)
      throw new ParameterException (aSpec.commandLine (), "The value of --max-combinations must be greater than 0");
    final XmlPermSettings ret = new XmlPermSettings ().setCombine (m_bCombine).setMaxCombinations (m_nMaxCombinations);
    if (m_aSeed != null)
      ret.setSeed (m_aSeed.longValue ());
    for (final File aDir : m_aResourceDirs)
    {
      if (!aDir.isDirectory ())
        throw new ParameterException (aSpec.commandLine (), "The resource folder '" + aDir.getPath () + "' does not exist");
      ret.addResourceDirectory (aDir.toPath ());
    }
    return ret;
  }
}
