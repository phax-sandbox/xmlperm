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
import java.util.Locale;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.concurrent.Immutable;
import com.helger.base.log.ILogHandler;
import com.helger.base.string.StringHelper;
import com.helger.diagnostics.error.IError;
import com.helger.diagnostics.error.SingleError;
import com.helger.diagnostics.error.level.EErrorLevel;
import com.helger.phoxtrot.xsd.XsdError;

import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.ParameterException;

/**
 * Helper methods for the commands.
 *
 * @author Philip Helger
 */
@Immutable
final class CliHelper
{
  private CliHelper ()
  {}

  /**
   * Get the text of an error for the output. The message of a linked exception is omitted if the
   * error text already contains it, as it is the case for XML parsing errors.
   *
   * @param aError
   *        The error. May not be <code>null</code>.
   * @return The text to print. Never <code>null</code>.
   */
  @NonNull
  private static String _getErrorText (@NonNull final IError aError)
  {
    final String sExMsg = aError.getLinkedExceptionMessage ();
    if (StringHelper.isNotEmpty (sExMsg))
    {
      final String sErrorText = aError.getErrorText (Locale.ROOT);
      if (sErrorText != null && sErrorText.contains (sExMsg))
        return SingleError.builder (aError).linkedException (null).build ().getAsStringLocaleIndepdent ();
    }
    return aError.getAsStringLocaleIndepdent ();
  }

  /**
   * Log all provided errors and warnings with their level.
   *
   * @param aLog
   *        The log handler to use. May not be <code>null</code>.
   * @param aErrors
   *        The errors to log. May not be <code>null</code>.
   */
  static void logErrors (@NonNull final ILogHandler aLog, @NonNull final Iterable <? extends IError> aErrors)
  {
    for (final IError aError : aErrors)
      if (aError.getErrorLevel ().isGE (EErrorLevel.ERROR))
        aLog.error (_getErrorText (aError));
      else
        aLog.warn (_getErrorText (aError));
  }

  /**
   * Get the text of an XML Schema validation error with its location.
   *
   * @param aError
   *        The error. May not be <code>null</code>.
   * @return The text. Never <code>null</code>.
   */
  @NonNull
  static String getXsdErrorText (@NonNull final XsdError aError)
  {
    final StringBuilder aSB = new StringBuilder ();
    if (aError.line () > 0)
    {
      aSB.append ('[').append (aError.line ());
      if (aError.column () > 0)
        aSB.append (':').append (aError.column ());
      aSB.append ("] ");
    }
    return aSB.append (aError.toString ()).toString ();
  }

  /**
   * Make sure the provided input file exists.
   *
   * @param aSpec
   *        The command, for usage errors. May not be <code>null</code>.
   * @param aFile
   *        The file to check. May not be <code>null</code>.
   * @throws ParameterException
   *         If the file does not exist.
   */
  static void checkInputFile (@NonNull final CommandSpec aSpec, @NonNull final File aFile)
  {
    if (!aFile.isFile ())
      throw new ParameterException (aSpec.commandLine (), "The file '" + aFile.getPath () + "' does not exist");
  }
}
