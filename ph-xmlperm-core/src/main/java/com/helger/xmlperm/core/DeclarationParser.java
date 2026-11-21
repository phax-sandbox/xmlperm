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
package com.helger.xmlperm.core;

import java.util.function.Consumer;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.xmlperm.api.MutationParameters;

/**
 * Parser for the data of a mutation declaration processing instruction.
 * <p>
 * Grammar (whitespace is any XML whitespace):
 *
 * <pre>
 * data  := ws* (item (ws+ item)*)? ws*
 * item  := key (ws* '=' ws* value)?
 * key   := [A-Za-z_] [A-Za-z0-9_.-]*
 * value := '"' [^"]* '"' | "'" [^']* "'"
 * </pre>
 *
 * There are no escape sequences: a value containing a double quote must use single quotes and vice
 * versa. Keys are case insensitive.
 *
 * @author Philip Helger
 */
@Immutable
public final class DeclarationParser
{
  private DeclarationParser ()
  {}

  private static boolean _isWhitespace (final char c)
  {
    return c == ' ' || c == '\t' || c == '\n' || c == '\r';
  }

  private static boolean _isKeyStart (final char c)
  {
    return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '_';
  }

  private static boolean _isKeyPart (final char c)
  {
    return _isKeyStart (c) || (c >= '0' && c <= '9') || c == '-' || c == '.';
  }

  /**
   * Parse the data of a declaration processing instruction.
   *
   * @param sData
   *        The processing instruction data. May not be <code>null</code>.
   * @param aErrorHandler
   *        The handler that receives a syntax error. May not be <code>null</code>.
   * @return The parsed parameters or <code>null</code> if the data has a syntax error. The
   *         returned parameters may be empty.
   */
  @Nullable
  public static MutationParameters parse (@NonNull final String sData, @NonNull final Consumer <String> aErrorHandler)
  {
    final MutationParameters ret = new MutationParameters ();
    final int nLen = sData.length ();
    int nPos = 0;
    while (true)
    {
      // Skip leading whitespace
      final int nBeforeWs = nPos;
      while (nPos < nLen && _isWhitespace (sData.charAt (nPos)))
        nPos++;
      if (nPos >= nLen)
        break;
      if (nPos == nBeforeWs && nPos > 0)
      {
        aErrorHandler.accept ("Expected whitespace before position " + (nPos + 1) + " of the declaration");
        return null;
      }

      // Key
      if (!_isKeyStart (sData.charAt (nPos)))
      {
        aErrorHandler.accept ("Expected a key at position " + (nPos + 1) + " of the declaration but found '" +
                              sData.charAt (nPos) +
                              "'");
        return null;
      }
      final int nKeyStart = nPos;
      while (nPos < nLen && _isKeyPart (sData.charAt (nPos)))
        nPos++;
      final String sKey = sData.substring (nKeyStart, nPos);

      // Optional '=' - look ahead over whitespace
      int nLookAhead = nPos;
      while (nLookAhead < nLen && _isWhitespace (sData.charAt (nLookAhead)))
        nLookAhead++;
      if (nLookAhead < nLen && sData.charAt (nLookAhead) == '=')
      {
        nPos = nLookAhead + 1;
        while (nPos < nLen && _isWhitespace (sData.charAt (nPos)))
          nPos++;
        if (nPos >= nLen)
        {
          aErrorHandler.accept ("Missing value for key '" + sKey + "'");
          return null;
        }
        final char cQuote = sData.charAt (nPos);
        if (cQuote != '"' && cQuote != '\'')
        {
          aErrorHandler.accept ("The value of key '" + sKey + "' must be enclosed in double or single quotes");
          return null;
        }
        final int nEnd = sData.indexOf (cQuote, nPos + 1);
        if (nEnd < 0)
        {
          aErrorHandler.accept ("The value of key '" + sKey + "' is not terminated by a " +
                                (cQuote == '"' ? "double" : "single") +
                                " quote");
          return null;
        }
        ret.add (sKey, sData.substring (nPos + 1, nEnd));
        nPos = nEnd + 1;
      }
      else
      {
        // Flag without a value
        ret.add (sKey, null);
      }
    }
    return ret;
  }
}
