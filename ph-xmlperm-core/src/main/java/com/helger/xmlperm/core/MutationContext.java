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

import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;
import java.util.function.Function;

import javax.xml.XMLConstants;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Document;
import org.w3c.dom.Node;

import com.helger.annotation.Nonempty;
import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.diagnostics.error.IError;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.xml.namespace.MapBasedNamespaceContext;
import com.helger.xml.sax.StringSAXInputSource;
import com.helger.xmlperm.api.IMutationContext;
import com.helger.xmlperm.api.IMutationTarget;
import com.helger.xmlperm.api.MutationParameters;
import com.helger.xmlperm.api.SchemaElementInfo;
import com.helger.xmlperm.api.SchemaTypeInfo;

/**
 * Default implementation of {@link IMutationContext} for a single declaration.
 *
 * @author Philip Helger
 */
@NotThreadSafe
final class MutationContext implements IMutationContext
{
  /** The name of the element that wraps a parsed fragment */
  private static final String FRAGMENT_WRAPPER = "xmlperm-fragment";

  private final MutationParameters m_aParams;
  private final MapBasedNamespaceContext m_aNsCtx;
  private final Random m_aRandom;
  private final Consumer <String> m_aErrorHandler;
  private final Consumer <String> m_aWarningHandler;
  private final Function <IMutationTarget, SchemaTypeInfo> m_aSchemaTypeResolver;
  private final Function <IMutationTarget, SchemaElementInfo> m_aSchemaElementResolver;
  private final Function <String, Path> m_aResourceResolver;

  MutationContext (@NonNull final MutationParameters aParams,
                   @NonNull final MapBasedNamespaceContext aNsCtx,
                   @NonNull final Random aRandom,
                   @NonNull final Consumer <String> aErrorHandler,
                   @NonNull final Consumer <String> aWarningHandler,
                   @NonNull final Function <IMutationTarget, SchemaTypeInfo> aSchemaTypeResolver,
                   @NonNull final Function <IMutationTarget, SchemaElementInfo> aSchemaElementResolver,
                   @NonNull final Function <String, Path> aResourceResolver)
  {
    m_aParams = aParams;
    m_aNsCtx = aNsCtx;
    m_aRandom = aRandom;
    m_aErrorHandler = aErrorHandler;
    m_aWarningHandler = aWarningHandler;
    m_aSchemaTypeResolver = aSchemaTypeResolver;
    m_aSchemaElementResolver = aSchemaElementResolver;
    m_aResourceResolver = aResourceResolver;
  }

  @NonNull
  public MutationParameters getParameters ()
  {
    return m_aParams;
  }

  @NonNull
  public MapBasedNamespaceContext getNamespaceContext ()
  {
    return m_aNsCtx;
  }

  @NonNull
  public Random getRandom ()
  {
    return m_aRandom;
  }

  @Nullable
  public SchemaTypeInfo getSchemaTypeInfo (@NonNull final IMutationTarget aTarget)
  {
    return m_aSchemaTypeResolver.apply (aTarget);
  }

  @Nullable
  public SchemaElementInfo getSchemaElementInfo (@NonNull final IMutationTarget aTarget)
  {
    return m_aSchemaElementResolver.apply (aTarget);
  }

  @Nullable
  public Path resolveResource (@NonNull final String sPath)
  {
    return m_aResourceResolver.apply (sPath);
  }

  @NonNull
  private static String _escapeAttrValue (@NonNull final String s)
  {
    return s.replace ("&", "&amp;").replace ("<", "&lt;").replace ("\"", "&quot;");
  }

  @Nullable
  public Node parseFragment (@NonNull final String sFragment)
  {
    // Wrap the fragment in an element that declares all namespaces in scope at the declaration, so
    // that the fragment can use the same prefixes
    final StringBuilder aSB = new StringBuilder ();
    aSB.append ('<').append (FRAGMENT_WRAPPER);
    for (final Map.Entry <String, String> aEntry : m_aNsCtx.getPrefixToNamespaceURIMap ().entrySet ())
    {
      aSB.append (" xmlns");
      if (!XMLConstants.DEFAULT_NS_PREFIX.equals (aEntry.getKey ()))
        aSB.append (':').append (aEntry.getKey ());
      aSB.append ("=\"").append (_escapeAttrValue (aEntry.getValue ())).append ('"');
    }
    aSB.append ('>').append (sFragment).append ("</").append (FRAGMENT_WRAPPER).append ('>');

    final ErrorList aErrorList = new ErrorList ();
    final Document aDoc = XmlPermDomReader.read (new StringSAXInputSource (aSB.toString ()), aErrorList);
    if (aDoc == null)
    {
      final IError aFirst = aErrorList.getFirstOrNull ();
      error ("The XML fragment '" + sFragment + "' is not well-formed" +
             (aFirst != null ? ": " + aFirst.getErrorText (Locale.ROOT) : ""));
      return null;
    }
    return aDoc.getDocumentElement ();
  }

  public void error (@NonNull @Nonempty final String sErrorText)
  {
    m_aErrorHandler.accept (sErrorText);
  }

  public void warn (@NonNull @Nonempty final String sWarningText)
  {
    m_aWarningHandler.accept (sWarningText);
  }
}
