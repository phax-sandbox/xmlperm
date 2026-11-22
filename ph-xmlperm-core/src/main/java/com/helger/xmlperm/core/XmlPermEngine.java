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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Random;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import javax.xml.XMLConstants;
import javax.xml.namespace.QName;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.ProcessingInstruction;

import com.helger.annotation.Nonnegative;
import com.helger.annotation.concurrent.ThreadSafe;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.functional.IThrowingConsumer;
import com.helger.base.io.nonblocking.NonBlockingByteArrayInputStream;
import com.helger.base.location.SimpleLocation;
import com.helger.base.string.StringImplode;
import com.helger.base.string.StringParser;
import com.helger.base.wrapper.Wrapper;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.diagnostics.error.SingleError;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.xml.namespace.MapBasedNamespaceContext;
import com.helger.xml.sax.InputSourceFactory;
import com.helger.xmlperm.api.IMutationTarget;
import com.helger.xmlperm.api.IMutationVariant;
import com.helger.xmlperm.api.IMutatorSpi;
import com.helger.xmlperm.api.ISchemaTypeLookup;
import com.helger.xmlperm.api.ISchemaTypeSource;
import com.helger.xmlperm.api.IXPathDocumentEvaluator;
import com.helger.xmlperm.api.IXPathEvaluator;
import com.helger.xmlperm.api.MutationParameters;
import com.helger.xmlperm.api.MutatorParam;
import com.helger.xmlperm.api.SchemaElementInfo;
import com.helger.xmlperm.api.SchemaTypeInfo;

/**
 * The XMLPerm engine. It works in two steps:
 * <ol>
 * <li>{@link #analyze(byte[], String)} parses a document, finds all mutation declarations, resolves
 * their targets and lets the mutators create the variants. All problems are collected in the error
 * list of the returned {@link XmlPermAnalysis}.</li>
 * <li>{@link #generate(XmlPermAnalysis, IThrowingConsumer)} creates the mutated documents one by
 * one and passes them to a consumer, which may write them to disk, validate them or keep them in
 * memory.</li>
 * </ol>
 * The input is parsed only once. Each generated document is a deep copy of the analysed document
 * (from which the declarations were removed) with the mutations applied, so no re-parsing or
 * re-serialising is needed between documents.
 *
 * @author Philip Helger
 */
@ThreadSafe
public final class XmlPermEngine
{
  /**
   * A single variant of a declaration, with its 1-based index over all targets of the declaration.
   */
  private record DeclarationVariant (MutationDeclaration.@NonNull Target target,
                                     @Nonnegative int variantIndex,
                                     @NonNull IMutationVariant variant)
  {}

  private final XmlPermSettings m_aSettings;

  /**
   * Create an engine with default settings.
   */
  public XmlPermEngine ()
  {
    this (new XmlPermSettings ());
  }

  /**
   * Create an engine with the passed settings.
   *
   * @param aSettings
   *        The settings to use. May not be <code>null</code>. They are copied, so later changes
   *        have no effect.
   */
  public XmlPermEngine (@NonNull final XmlPermSettings aSettings)
  {
    ValueEnforcer.notNull (aSettings, "Settings");
    m_aSettings = aSettings.getClone ();
  }

  /**
   * @return A copy of the settings of this engine. Never <code>null</code>.
   */
  @NonNull
  public XmlPermSettings getSettings ()
  {
    return m_aSettings.getClone ();
  }

  private static void _collectDeclarationPisRecursive (@NonNull final Node aParent,
                                                       @NonNull final ICommonsList <ProcessingInstruction> aTarget)
  {
    for (Node aChild = aParent.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
    {
      if (XmlPermDomHelper.isDeclarationPi (aChild))
        aTarget.add ((ProcessingInstruction) aChild);
      else
        if (aChild.getNodeType () == Node.ELEMENT_NODE)
          _collectDeclarationPisRecursive (aChild, aTarget);
    }
  }

  private static int _countNewlines (@NonNull final String s)
  {
    int ret = 0;
    for (int i = 0; i < s.length (); ++i)
      if (s.charAt (i) == '\n')
        ret++;
    return ret;
  }

  /**
   * The DOM has no line numbers, so a second, streaming pass determines the start line of each
   * declaration. Both passes see the processing instructions in document order.
   */
  @NonNull
  private static ICommonsList <Integer> _readDeclarationLines (final byte @NonNull [] aXML)
  {
    final ICommonsList <Integer> ret = new CommonsArrayList <> ();
    final XMLInputFactory aFactory = XMLInputFactory.newDefaultFactory ();
    aFactory.setProperty (XMLInputFactory.SUPPORT_DTD, Boolean.FALSE);
    aFactory.setProperty (XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.FALSE);
    try
    {
      final XMLStreamReader aReader = aFactory.createXMLStreamReader (new NonBlockingByteArrayInputStream (aXML));
      try
      {
        while (aReader.hasNext ())
          if (aReader.next () == XMLStreamConstants.PROCESSING_INSTRUCTION &&
              CXmlPerm.isDeclarationPiTarget (aReader.getPITarget ()))
          {
            // The location is the end of the processing instruction
            final String sData = aReader.getPIData ();
            final int nEndLine = aReader.getLocation ().getLineNumber ();
            ret.add (Integer.valueOf (nEndLine < 0 ? -1 : nEndLine - _countNewlines (sData == null ? "" : sData)));
          }
      }
      finally
      {
        aReader.close ();
      }
    }
    catch (final XMLStreamException ex)
    {
      // Ignore - the DOM parser already accepted the document; lines stay unknown
    }
    return ret;
  }

  private static boolean _isBeforeDocumentElement (@NonNull final Node aNode)
  {
    if (!(aNode.getParentNode () instanceof Document))
      return false;
    for (Node aSibling = aNode.getNextSibling (); aSibling != null; aSibling = aSibling.getNextSibling ())
      if (aSibling.getNodeType () == Node.ELEMENT_NODE)
        return true;
    return false;
  }

  /**
   * The content of the optional document declaration.
   *
   * @param notation
   *        The selected processing instruction target. <code>null</code> for both.
   * @param seed
   *        The seed for random values. <code>null</code> if not set.
   */
  private record DocumentDeclaration (@Nullable String notation,
                                      @Nullable Long seed,
                                      @Nullable EXPathVersion xpathVersion)
  {}

  /**
   * Check a document declaration.
   *
   * @return The content, or <code>null</code> if an error was reported.
   */
  @Nullable
  private static DocumentDeclaration _checkDocumentDeclaration (@NonNull final ProcessingInstruction aPi,
                                                                @NonNull final MutationParameters aParams,
                                                                final boolean bHasDocumentDeclaration,
                                                                @NonNull final Consumer <String> aErrorHandler)
  {
    if (bHasDocumentDeclaration)
    {
      aErrorHandler.accept ("Only one document declaration is allowed");
      return null;
    }
    if (!_isBeforeDocumentElement (aPi))
    {
      aErrorHandler.accept ("The document declaration must be placed before the root element");
      return null;
    }
    for (final String sKey : aParams.getAllKeys ())
    {
      if (!CXmlPerm.isDocumentKey (sKey) || aParams.getCount (sKey) != 1)
      {
        aErrorHandler.accept ("The document declaration may only contain the keys '" +
                              CXmlPerm.KEY_NOTATION +
                              "', '" +
                              CXmlPerm.KEY_SEED +
                              "', '" +
                              CXmlPerm.KEY_XPATH_VERSION +
                              "' and '" +
                              CXmlPerm.KEY_GENERATED_FROM +
                              "', each once");
        return null;
      }
      if (aParams.getFirst (sKey) == null)
      {
        aErrorHandler.accept ("The key '" + sKey + "' of the document declaration requires a value");
        return null;
      }
    }

    String sNotation = null;
    if (aParams.has (CXmlPerm.KEY_NOTATION))
    {
      final String sValue = aParams.getFirst (CXmlPerm.KEY_NOTATION);
      for (final String sTarget : new String [] { CXmlPerm.PI_TARGET_XMUTE, CXmlPerm.PI_TARGET_XMLPERM })
        if (sTarget.equalsIgnoreCase (sValue))
          sNotation = sTarget;
      if (sNotation == null)
      {
        aErrorHandler.accept ("Invalid value '" +
                              sValue +
                              "' of key '" +
                              CXmlPerm.KEY_NOTATION +
                              "'. Allowed are '" +
                              CXmlPerm.PI_TARGET_XMUTE +
                              "' and '" +
                              CXmlPerm.PI_TARGET_XMLPERM +
                              "'");
        return null;
      }
    }

    Long aSeed = null;
    if (aParams.has (CXmlPerm.KEY_SEED))
    {
      final String sValue = aParams.getFirst (CXmlPerm.KEY_SEED);
      aSeed = StringParser.parseLongObj (sValue.trim ());
      if (aSeed == null)
      {
        aErrorHandler.accept ("Invalid value '" +
                              sValue +
                              "' of key '" +
                              CXmlPerm.KEY_SEED +
                              "'. An integer is required");
        return null;
      }
    }
    EXPathVersion eXPathVersion = null;
    if (aParams.has (CXmlPerm.KEY_XPATH_VERSION))
    {
      final String sValue = aParams.getFirst (CXmlPerm.KEY_XPATH_VERSION);
      eXPathVersion = EXPathVersion.getFromIDOrNull (sValue.trim ());
      if (eXPathVersion == null)
      {
        aErrorHandler.accept ("Invalid value '" +
                              sValue +
                              "' of key '" +
                              CXmlPerm.KEY_XPATH_VERSION +
                              "'. Allowed are '" +
                              EXPathVersion.XPATH_10.getID () +
                              "' and '" +
                              EXPathVersion.XPATH_31.getID () +
                              "'");
        return null;
      }
    }
    return new DocumentDeclaration (sNotation, aSeed, eXPathVersion);
  }

  @Nullable
  private static SchemaTypeInfo _getSchemaTypeInfo (@NonNull final ISchemaTypeLookup aLookup,
                                                    @NonNull final IMutationTarget aTarget)
  {
    final Node aNode = aTarget.getNode ();
    if (aNode == null)
      return null;
    return switch (aTarget.getType ())
    {
      case ELEMENT -> aLookup.getTypeInfo (XmlPermDomHelper.getElementPath ((Element) aNode), null);
      case ATTRIBUTE ->
      {
        final String sNamespaceUri = aNode.getNamespaceURI ();
        final String sLocalName = aNode.getLocalName () != null ? aNode.getLocalName () : aNode.getNodeName ();
        yield aLookup.getTypeInfo (XmlPermDomHelper.getElementPath (aTarget.getOwnerElement ()),
                                   new QName (sNamespaceUri == null ? XMLConstants.NULL_NS_URI : sNamespaceUri,
                                              sLocalName));
      }
      // The text of an element is governed by the type of the element
      case TEXT, CDATA -> aNode.getParentNode () instanceof final Element aParent ? aLookup.getTypeInfo (XmlPermDomHelper.getElementPath (aParent),
                                                                                                         null) : null;
      default -> null;
    };
  }

  @Nullable
  private static SchemaElementInfo _getSchemaElementInfo (@NonNull final ISchemaTypeLookup aLookup,
                                                          @NonNull final IMutationTarget aTarget)
  {
    final Element aElement = switch (aTarget.getType ())
    {
      case ELEMENT -> (Element) aTarget.getNode ();
      case ATTRIBUTE -> aTarget.getOwnerElement ();
      default -> null;
    };
    return aElement == null ? null : aLookup.getElementInfo (XmlPermDomHelper.getElementPath (aElement));
  }


  /**
   * @return The variants with the given names, in the order of the mutator. A name that the mutator
   *         did not create is an error.
   */
  @NonNull
  private static ICommonsList <IMutationVariant> _selectVariants (@NonNull final ICommonsList <IMutationVariant> aVariants,
                                                                  @NonNull final ICommonsList <String> aNames,
                                                                  @NonNull final MutationTarget aTarget,
                                                                  @NonNull final MutationContext aCtx)
  {
    for (final String sName : aNames)
      if (aVariants.containsNone (x -> x.getName ().equals (sName)))
        aCtx.error ("The mutator creates no variant '" + sName + "' for " + aTarget.getDisplayName () + ". Its variants are: " +
                    StringImplode.imploder ().source (aVariants, x -> "'" + x.getName () + "'").separator (", ").build ());
    return aVariants.getAll (x -> aNames.contains (x.getName ()));
  }
  /**
   * Check that every <code>recompute-xpath</code> is directly followed by its
   * <code>recompute-value</code>, and that both have a value that is not blank.
   */
  private static void _validateRecomputePairs (@NonNull final MutationParameters aParams, @NonNull final MutationContext aCtx)
  {
    int nPair = 0;
    boolean bOpen = false;
    for (final MutationParameters.Entry aEntry : aParams.getAllEntries ())
    {
      final String sKey = aEntry.key ();
      final boolean bXPath = CXmlPerm.KEY_RECOMPUTE_XPATH.equals (sKey);
      final boolean bValue = CXmlPerm.KEY_RECOMPUTE_VALUE.equals (sKey);
      if (bOpen && !bValue)
      {
        aCtx.error ("The key '" +
                    CXmlPerm.KEY_RECOMPUTE_XPATH +
                    "' of pair " +
                    nPair +
                    " must be followed directly by '" +
                    CXmlPerm.KEY_RECOMPUTE_VALUE +
                    "', not by '" +
                    sKey +
                    "'");
        bOpen = false;
      }
      if (bXPath)
      {
        nPair++;
        bOpen = true;
      }
      else
        if (bValue)
        {
          if (bOpen)
            bOpen = false;
          else
            aCtx.error ("The key '" +
                        CXmlPerm.KEY_RECOMPUTE_VALUE +
                        "' must follow directly after a '" +
                        CXmlPerm.KEY_RECOMPUTE_XPATH +
                        "'");
        }
      if ((bXPath || bValue) && aEntry.value () != null && aEntry.value ().isBlank ())
        aCtx.error ("The key '" + sKey + "' requires a value");
    }
    if (bOpen)
      aCtx.error ("The key '" + CXmlPerm.KEY_RECOMPUTE_XPATH + "' of pair " + nPair + " has no '" + CXmlPerm.KEY_RECOMPUTE_VALUE + "'");
  }

  private static void _validateKeys (@NonNull final MutationParameters aParams,
                                     @NonNull final IMutatorSpi aMutator,
                                     @NonNull final MutationContext aCtx)
  {
    // Common keys that may occur only once
    for (final String sKey : new String [] { CXmlPerm.KEY_MUTATOR,
                                             CXmlPerm.KEY_ID,
                                             CXmlPerm.KEY_DESCRIPTION,
                                             CXmlPerm.KEY_TAGS,
                                             CXmlPerm.KEY_XPATH,
                                             CXmlPerm.KEY_NODE,
                                             CXmlPerm.KEY_SCHEMA_VALID,
                                             CXmlPerm.KEY_SCHEMA_INVALID,
                                             CXmlPerm.KEY_SCHEMATRON_VALID,
                                             CXmlPerm.KEY_SCHEMATRON_INVALID,
                                             CXmlPerm.KEY_SCHEMATRON_UNCHANGED })
      if (aParams.getCount (sKey) > 1)
        aCtx.error ("The key '" + sKey + "' may only be used once");

    // Expectation flags
    for (final String sKey : new String [] { CXmlPerm.KEY_SCHEMA_VALID,
                                             CXmlPerm.KEY_SCHEMA_INVALID,
                                             CXmlPerm.KEY_SCHEMATRON_UNCHANGED })
      if (aParams.getAll (sKey).isNotEmpty ())
        aCtx.error ("The key '" + sKey + "' is a flag and may not have a value");
    if (aParams.has (CXmlPerm.KEY_SCHEMA_VALID) && aParams.has (CXmlPerm.KEY_SCHEMA_INVALID))
      aCtx.error ("The keys '" +
                  CXmlPerm.KEY_SCHEMA_VALID +
                  "' and '" +
                  CXmlPerm.KEY_SCHEMA_INVALID +
                  "' cannot be combined");
    if (aParams.has (CXmlPerm.KEY_SCHEMATRON_UNCHANGED))
      for (final String sKey : new String [] { CXmlPerm.KEY_SCHEMATRON_VALID, CXmlPerm.KEY_SCHEMATRON_INVALID })
        if (aParams.has (sKey))
          aCtx.error ("The keys '" + CXmlPerm.KEY_SCHEMATRON_UNCHANGED + "' and '" + sKey + "' cannot be combined");

    // Keys with a value
    for (final String sKey : new String [] { CXmlPerm.KEY_XPATH,
                                             CXmlPerm.KEY_NODE,
                                             CXmlPerm.KEY_ATTRIBUTE,
                                             CXmlPerm.KEY_VARIANTS,
                                             CXmlPerm.KEY_RECOMPUTE_XPATH,
                                             CXmlPerm.KEY_RECOMPUTE_VALUE })
      if (aParams.has (sKey) && aParams.getAll (sKey).size () != aParams.getCount (sKey))
        aCtx.error ("The key '" + sKey + "' requires a value");
    _validateRecomputePairs (aParams, aCtx);

    // Mutator specific keys
    final ICommonsList <MutatorParam> aMutatorParams = aMutator.getAllParams ();
    for (final String sKey : aParams.getAllKeys ())
      if (!CXmlPerm.isCommonKey (sKey))
      {
        final MutatorParam aParam = aMutatorParams.findFirst (x -> x.name ().equals (sKey));
        if (aParam == null)
          aCtx.error ("The key '" + sKey + "' is not supported by mutator '" + aMutator.getName () + "'");
        else
          if (!aParam.repeatable () && aParams.getCount (sKey) > 1)
            aCtx.error ("The key '" + sKey + "' may only be used once");
      }
    for (final MutatorParam aParam : aMutatorParams)
      if (aParam.required () && !aParams.has (aParam.name ()))
        aCtx.error ("The mutator '" + aMutator.getName () + "' requires the key '" + aParam.name () + "'");
  }

  /**
   * Process a single declaration: parse it, find the mutator, resolve the targets and create the
   * variants.
   */
  private void _processDeclaration (@NonNull final ProcessingInstruction aPi,
                                    @NonNull final MutationDeclaration aDecl,
                                    @NonNull final MutationContext aCtx,
                                    @NonNull final MutationParameters aParams,
                                    @Nullable final Supplier <IXPathDocumentEvaluator> aXPathEvaluator)
  {
    final String sMutatorName = aParams.getFirst (CXmlPerm.KEY_MUTATOR);
    if (sMutatorName == null || sMutatorName.isEmpty ())
    {
      aCtx.error ("The key '" + CXmlPerm.KEY_MUTATOR + "' with the name of the mutator is missing");
      return;
    }
    final IMutatorSpi aMutator = m_aSettings.getMutatorRegistry ().getMutatorOfName (sMutatorName);
    if (aMutator == null)
    {
      aCtx.error ("Unknown mutator '" + sMutatorName + "'");
      return;
    }
    aDecl.setMutator (aMutator);

    _validateKeys (aParams, aMutator, aCtx);
    if (aDecl.hasErrors ())
      return;

    final ICommonsList <MutationTarget> aTargets = TargetResolver.resolve (aPi,
                                                                           aParams,
                                                                           aCtx.getNamespaceContext (),
                                                                           aXPathEvaluator,
                                                                           aCtx::error);
    if (aTargets == null)
      return;

    for (final MutationTarget aTarget : aTargets)
    {
      if (!aMutator.getAllSupportedTargetTypes ().contains (aTarget.getType ()))
      {
        aCtx.error ("The mutator '" + aMutator.getName () + "' cannot be applied to " + aTarget.getDisplayName ());
        continue;
      }
      if (!aTarget.exists () && !aMutator.isSupportingAbsentAttribute ())
      {
        aCtx.error ("The " + aTarget.getDisplayName () + " does not exist");
        continue;
      }
      ICommonsList <IMutationVariant> aVariants = aMutator.createVariants (aCtx, aTarget);
      if (aParams.has (CXmlPerm.KEY_VARIANTS) && !aDecl.hasErrors ())
        aVariants = _selectVariants (aVariants, aParams.getAll (CXmlPerm.KEY_VARIANTS), aTarget, aCtx);
      if (aVariants.isEmpty () && !aDecl.hasErrors ())
        aCtx.warn ("The mutator '" + aMutator.getName () + "' created no variant for " + aTarget.getDisplayName ());
      aDecl.addTarget (new MutationDeclaration.Target (aTarget, aVariants));
    }

    // The values to recompute after the mutation: the n-th xpath with the n-th value
    if (aParams.has (CXmlPerm.KEY_RECOMPUTE_XPATH))
    {
      final ICommonsList <String> aXPaths = aParams.getAll (CXmlPerm.KEY_RECOMPUTE_XPATH);
      final ICommonsList <String> aValues = aParams.getAll (CXmlPerm.KEY_RECOMPUTE_VALUE);
      final ICommonsList <XmlPermRecompute.Pair> aPairs = new CommonsArrayList <> ();
      for (int i = 0; i < aXPaths.size (); ++i)
        aPairs.add (new XmlPermRecompute.Pair (aXPaths.get (i), aValues.get (i)));
      aDecl.setRecompute (new XmlPermRecompute (aPairs, aCtx.getNamespaceContext (), aPi.getParentNode ()));
    }
  }

  @NonNull
  private static ICommonsList <DeclarationVariant> _getAllVariants (@NonNull final MutationDeclaration aDecl)
  {
    final ICommonsList <DeclarationVariant> ret = new CommonsArrayList <> ();
    int nVariantIndex = 0;
    for (final MutationDeclaration.Target aTarget : aDecl.targets ())
      for (int i = 0; i < aTarget.getVariantCount (); ++i)
        ret.add (new DeclarationVariant (aTarget, ++nVariantIndex, aTarget.getVariantAt (i)));
    return ret;
  }

  /**
   * Analyse a document. The bytes are parsed once into a DOM, which is then used to create all
   * documents.
   *
   * @param aXML
   *        The XML document. May not be <code>null</code>.
   * @param sResourceID
   *        An ID of the document used in error locations, e.g. the file name. May be
   *        <code>null</code>.
   * @return The analysis. Never <code>null</code>. Check {@link XmlPermAnalysis#hasErrors()} before
   *         generating.
   */
  @NonNull
  public XmlPermAnalysis analyze (final byte @NonNull [] aXML, @Nullable final String sResourceID)
  {
    return analyze (aXML, sResourceID, null);
  }

  /**
   * Resolve a file referenced by a declaration, confined to the allowed folders.
   *
   * @return The real path of the readable file, or <code>null</code> if an error was reported.
   */
  @Nullable
  private static Path _resolveResource (@NonNull final String sPath,
                                        @NonNull final ICommonsList <Path> aRoots,
                                        @NonNull final Consumer <String> aErrorHandler)
  {
    if (aRoots.isEmpty ())
    {
      aErrorHandler.accept ("The file '" +
                            sPath +
                            "' cannot be read: the input has no folder and no resource folder is configured");
      return null;
    }
    final Path aPath;
    try
    {
      aPath = Path.of (sPath);
    }
    catch (final InvalidPathException ex)
    {
      aErrorHandler.accept ("Invalid file name '" + sPath + "': " + ex.getMessage ());
      return null;
    }
    boolean bOutside = false;
    for (final Path aRoot : aRoots)
      try
      {
        final Path aRealRoot = aRoot.toRealPath ();
        final Path aCandidate = aPath.isAbsolute () ? aPath : aRealRoot.resolve (aPath);
        if (!Files.isRegularFile (aCandidate))
          continue;
        // The real path, after symbolic links, must stay inside the folder
        final Path aReal = aCandidate.toRealPath ();
        if (aReal.startsWith (aRealRoot) && Files.isReadable (aReal))
          return aReal;
        bOutside = true;
      }
      catch (final IOException ex)
      {
        // A folder or file that does not exist: try the next folder
      }
    aErrorHandler.accept (bOutside ? "The file '" + sPath + "' is outside of the allowed folders " + aRoots
                                   : "The file '" + sPath + "' was not found in the allowed folders " + aRoots);
    return null;
  }

  /**
   * Analyse a document. The bytes are parsed once into a DOM, which is then used to create all
   * documents.
   *
   * @param aXML
   *        The XML document. May not be <code>null</code>.
   * @param sResourceID
   *        An ID of the document used in error locations, e.g. the file name. May be
   *        <code>null</code>.
   * @param aBaseDirectory
   *        The folder of the document, from which declarations may read files (besides the resource
   *        folders of the settings). May be <code>null</code>.
   * @return The analysis. Never <code>null</code>. Check {@link XmlPermAnalysis#hasErrors()} before
   *         generating.
   */
  @NonNull
  public XmlPermAnalysis analyze (final byte @NonNull [] aXML,
                                  @Nullable final String sResourceID,
                                  @Nullable final Path aBaseDirectory)
  {
    ValueEnforcer.notNull (aXML, "XML");
    final ICommonsList <Path> aResourceRoots = new CommonsArrayList <> ();
    if (aBaseDirectory != null)
      aResourceRoots.add (aBaseDirectory);
    aResourceRoots.addAll (m_aSettings.getAllResourceDirectories ());

    final ErrorList aErrorList = new ErrorList ();
    final Document aDoc = XmlPermDomReader.read (InputSourceFactory.create (aXML), aErrorList);
    final ICommonsList <MutationDeclaration> aDecls = new CommonsArrayList <> ();
    if (aDoc == null)
      return new XmlPermAnalysis (sResourceID,
                                  null,
                                  aDecls,
                                  aErrorList,
                                  m_aSettings.getSeed (),
                                  m_aSettings.isSeedExplicit () ? ESeedSource.PARAMETER : ESeedSource.DEFAULT,
                                  null,
                                  EXPathVersion.DEFAULT);

    final ICommonsList <ProcessingInstruction> aAllPis = new CommonsArrayList <> ();
    _collectDeclarationPisRecursive (aDoc, aAllPis);
    final ICommonsList <Integer> aAllLines = _readDeclarationLines (aXML);

    // The optional document declaration selects the processing instruction target of the
    // declarations and the seed
    ProcessingInstruction aDocDeclPi = null;
    DocumentDeclaration aDocDecl = null;
    final ICommonsList <ProcessingInstruction> aPis = new CommonsArrayList <> ();
    final ICommonsList <Integer> aLines = new CommonsArrayList <> ();
    for (int i = 0; i < aAllPis.size (); ++i)
    {
      final ProcessingInstruction aPi = aAllPis.get (i);
      final int nLine = i < aAllLines.size () ? aAllLines.get (i).intValue () : -1;
      final MutationParameters aParams = DeclarationParser.parse (aPi.getData (), x -> {});
      if (aParams != null && aParams.getAllKeys ().containsAny (CXmlPerm::isDocumentKey))
      {
        final DocumentDeclaration aChecked = _checkDocumentDeclaration (aPi,
                                                                        aParams,
                                                                        aDocDeclPi != null,
                                                                        sErrorText -> aErrorList.add (SingleError.builderError ()
                                                                                                                 .errorLocation (new SimpleLocation (sResourceID,
                                                                                                                                                     nLine,
                                                                                                                                                     -1))
                                                                                                                 .errorText (sErrorText)
                                                                                                                 .build ()));
        if (aChecked != null)
        {
          aDocDeclPi = aPi;
          aDocDecl = aChecked;
        }
      }
      else
      {
        aPis.add (aPi);
        aLines.add (Integer.valueOf (nLine));
      }
    }
    final String sNotation = aDocDecl == null ? null : aDocDecl.notation ();
    // An explicitly set seed overrides the one of the document
    final ESeedSource eSeedSource = m_aSettings.isSeedExplicit () ? ESeedSource.PARAMETER
                                                                  : aDocDecl != null && aDocDecl.seed () != null
                                                                                                                 ? ESeedSource.DOCUMENT
                                                                                                                 : ESeedSource.DEFAULT;
    final long nSeed = eSeedSource == ESeedSource.DOCUMENT ? aDocDecl.seed ().longValue () : m_aSettings.getSeed ();
    if (sNotation != null)
    {
      // Declarations of the other target stay in the document
      for (int i = aPis.size () - 1; i >= 0; --i)
        if (!sNotation.equals (aPis.get (i).getTarget ()))
        {
          aPis.remove (i);
          aLines.remove (i);
        }
    }
    else
      if (aPis.containsAny (x -> CXmlPerm.PI_TARGET_XMUTE.equals (x.getTarget ())) &&
          aPis.containsAny (x -> CXmlPerm.PI_TARGET_XMLPERM.equals (x.getTarget ())))
        aErrorList.add (SingleError.builderError ()
                                   .errorLocation (new SimpleLocation (sResourceID))
                                   .errorText ("The document uses both '" +
                                               CXmlPerm.PI_TARGET_XMUTE +
                                               "' and '" +
                                               CXmlPerm.PI_TARGET_XMLPERM +
                                               "' declarations. Select one with a document declaration like <?" +
                                               CXmlPerm.PI_TARGET_XMLPERM +
                                               " " +
                                               CXmlPerm.KEY_NOTATION +
                                               "=\"" +
                                               CXmlPerm.PI_TARGET_XMUTE +
                                               "\"?> before the root element")
                                   .build ());

    if (aPis.isEmpty ())
      aErrorList.add (SingleError.builderWarn ()
                                 .errorLocation (new SimpleLocation (sResourceID))
                                 .errorText ("The document contains no mutation declaration")
                                 .build ());

    // Other XPath versions than 1.0 need a registered evaluator, which prepares the document once
    final EXPathVersion eXPathVersion = aDocDecl != null && aDocDecl.xpathVersion () != null ? aDocDecl.xpathVersion ()
                                                                                             : EXPathVersion.DEFAULT;
    Supplier <IXPathDocumentEvaluator> aXPathEvaluator = null;
    if (eXPathVersion == EXPathVersion.XPATH_31)
    {
      final IXPathEvaluator aXPath31 = m_aSettings.getXPath31Evaluator ();
      if (aXPath31 == null)
        aErrorList.add (SingleError.builderError ()
                                   .errorLocation (new SimpleLocation (sResourceID))
                                   .errorText ("The document uses XPath " +
                                               eXPathVersion.getID () +
                                               ", but no XPath " +
                                               eXPathVersion.getID () +
                                               " evaluator is registered (it is part of ph-xmlperm-xsd)")
                                   .build ());
      else
      {
        final Wrapper <IXPathDocumentEvaluator> aPrepared = new Wrapper <> ();
        aXPathEvaluator = () -> {
          if (aPrepared.get () == null)
            aPrepared.set (aXPath31.createForDocument (aDoc));
          return aPrepared.get ();
        };
      }
    }
    final Supplier <IXPathDocumentEvaluator> aFinalXPathEvaluator = aXPathEvaluator;

    // The schema types are taken from the document as written, before anything is changed
    final ISchemaTypeSource aTypeSource = m_aSettings.getSchemaTypeSource ();
    final ISchemaTypeLookup aTypeLookup = aTypeSource == null || aPis.isEmpty () ? null
                                                                                 : aTypeSource.assess (XmlPermSerializer.getAsString (aDoc),
                                                                                                       sWarningText -> aErrorList.add (SingleError.builderWarn ()
                                                                                                                                                  .errorLocation (new SimpleLocation (sResourceID))
                                                                                                                                                  .errorText (sWarningText)
                                                                                                                                                  .build ()));
    final Function <IMutationTarget, SchemaTypeInfo> aTypeResolver = aTypeLookup == null ? x -> null
                                                                                         : x -> _getSchemaTypeInfo (aTypeLookup,
                                                                                                                    x);
    final Function <IMutationTarget, SchemaElementInfo> aElementResolver = aTypeLookup == null ? x -> null
                                                                                               : x -> _getSchemaElementInfo (aTypeLookup,
                                                                                                                             x);

    for (int i = 0; i < aPis.size (); ++i)
    {
      final ProcessingInstruction aPi = aPis.get (i);
      final int nLine = i < aLines.size () ? aLines.get (i).intValue () : -1;
      final MutationDeclaration aDecl = new MutationDeclaration (i + 1, aPi.getTarget (), nLine);
      aDecls.add (aDecl);

      final SimpleLocation aLocation = new SimpleLocation (sResourceID, nLine, -1);
      final String sPrefix = "Declaration " + aDecl.getIndex () + ": ";
      final MutationParameters aParams = DeclarationParser.parse (aPi.getData (), sErrorText -> {
        aDecl.setHasErrors ();
        aErrorList.add (SingleError.builderError ()
                                   .errorLocation (aLocation)
                                   .errorText (sPrefix + sErrorText)
                                   .build ());
      });
      if (aParams == null)
        continue;
      aDecl.setParameters (aParams);

      // Each declaration gets its own random generator, so that the values of one declaration do
      // not
      // depend on the other declarations
      final Random aRandom = new Random (nSeed * 31 + aDecl.getIndex ());
      final MapBasedNamespaceContext aNsCtx = XmlPermDomHelper.getInScopeNamespaceContext (aPi);
      final MutationContext aCtx = new MutationContext (aParams, aNsCtx, aRandom, sErrorText -> {
        aDecl.setHasErrors ();
        aErrorList.add (SingleError.builderError ()
                                   .errorLocation (aLocation)
                                   .errorText (sPrefix + sErrorText)
                                   .build ());
      },
                                                        sWarningText -> aErrorList.add (SingleError.builderWarn ()
                                                                                                   .errorLocation (aLocation)
                                                                                                   .errorText (sPrefix +
                                                                                                               sWarningText)
                                                                                                   .build ()),
                                                        aTypeResolver,
                                                        aElementResolver,
                                                        sPath -> _resolveResource (sPath,
                                                                                   aResourceRoots,
                                                                                   sErrorText -> {
                                                                                     aDecl.setHasErrors ();
                                                                                     aErrorList.add (SingleError.builderError ()
                                                                                                                .errorLocation (aLocation)
                                                                                                                .errorText (sPrefix +
                                                                                                                            sErrorText)
                                                                                                                .build ());
                                                                                   }));
      _processDeclaration (aPi, aDecl, aCtx, aParams, aFinalXPathEvaluator);
    }

    if (m_aSettings.isCombine () && !aErrorList.containsAtLeastOneError ())
    {
      long nProduct = 1;
      for (final MutationDeclaration aDecl : aDecls)
      {
        final int nCount = aDecl.getVariantCount ();
        if (nCount > 0)
        {
          nProduct = nProduct > m_aSettings.getMaxCombinations () ? nProduct : nProduct * nCount;
        }
      }
      if (nProduct > m_aSettings.getMaxCombinations ())
        aErrorList.add (SingleError.builderError ()
                                   .errorLocation (new SimpleLocation (sResourceID))
                                   .errorText ("Combine mode would create more than " +
                                               m_aSettings.getMaxCombinations () +
                                               " documents")
                                   .build ());
    }

    if (!aErrorList.containsAtLeastOneError ())
    {
      // Remove the declarations, then remember where the targets are. The variants keep no
      // references to the document, so they stay valid.
      for (final ProcessingInstruction aPi : aPis)
        XmlPermDomHelper.removeWithPrecedingWhitespace (aPi);
      if (aDocDeclPi != null)
        XmlPermDomHelper.removeWithPrecedingWhitespace (aDocDeclPi);
      for (final MutationDeclaration aDecl : aDecls)
        for (final MutationDeclaration.Target aTarget : aDecl.targets ())
          aTarget.setLocator (TargetLocator.create (aTarget.getTarget ()));

      // Recompute once per variant now, so that errors are errors of the declaration and not of the
      // generation
      final IXPathEvaluator aRecomputeXPath = eXPathVersion == EXPathVersion.XPATH_31 ? m_aSettings.getXPath31Evaluator () : null;
      for (final MutationDeclaration aDecl : aDecls)
        if (aDecl.hasRecompute ())
        {
          final XmlPermRecompute aRecompute = aDecl.getRecompute ();
          aRecompute.fixContextPath ();
          final SimpleLocation aLocation = new SimpleLocation (sResourceID, aDecl.getLineNumber (), -1);
          for (final DeclarationVariant aDV : _getAllVariants (aDecl))
          {
            final Document aCopy = (Document) aDoc.cloneNode (true);
            final Node aContext = aRecompute.resolveContext (aCopy);
            aDV.variant ().apply (aDV.target ().getLocator ().resolve (aCopy));
            final ICommonsList <String> aErrors = new CommonsArrayList <> ();
            if (aRecompute.apply (aContext, aRecomputeXPath, aErrors::add) == null)
            {
              aErrorList.add (SingleError.builderError ()
                                         .errorLocation (aLocation)
                                         .errorText ("Declaration " +
                                                     aDecl.getIndex () +
                                                     ": variant " +
                                                     aDV.variantIndex () +
                                                     " '" +
                                                     aDV.variant ().getName () +
                                                     "': " +
                                                     aErrors.getFirstOrNull ())
                                         .build ());
              break;
            }
          }
        }
    }
    return new XmlPermAnalysis (sResourceID, aDoc, aDecls, aErrorList, nSeed, eSeedSource, sNotation, eXPathVersion);
  }

  /**
   * Analyse a document from a file.
   *
   * @param aPath
   *        The file to read. May not be <code>null</code>. Its file name is used as resource ID.
   * @return The analysis. Never <code>null</code>.
   * @throws IOException
   *         if the file cannot be read
   * @see #analyze(byte[], String)
   */
  @NonNull
  public XmlPermAnalysis analyze (@NonNull final Path aPath) throws IOException
  {
    ValueEnforcer.notNull (aPath, "Path");
    return analyze (Files.readAllBytes (aPath), aPath.toString (), aPath.toAbsolutePath ().getParent ());
  }

  /**
   * Recompute the values of a declaration in a document copy.
   *
   * @throws IllegalStateException
   *         if the recompute fails - only possible in combine mode, because each variant on its own
   *         was recomputed during the analysis
   */
  @NonNull
  private static ICommonsList <String> _recompute (@NonNull final MutationDeclaration aDecl,
                                                   @Nullable final Node aContext,
                                                   @Nullable final IXPathEvaluator aXPath31)
  {
    final XmlPermRecompute aRecompute = aDecl.getRecompute ();
    if (aRecompute == null || aContext == null)
      return new CommonsArrayList <> ();
    final ICommonsList <String> aErrors = new CommonsArrayList <> ();
    final ICommonsList <String> ret = aRecompute.apply (aContext, aXPath31, aErrors::add);
    if (ret == null)
      throw new IllegalStateException ("Declaration " + aDecl.getIndex () + ": " + aErrors.getFirstOrNull ());
    return ret;
  }

  private static <EX extends Exception> long _generateSingle (@NonNull final XmlPermAnalysis aAnalysis,
                                                              @Nullable final IXPathEvaluator aXPath31,
                                                              @NonNull final IThrowingConsumer <? super MutationResult, EX> aConsumer) throws EX
  {
    final Document aBaseDoc = aAnalysis.getDocument ();
    int nIndex = 0;
    for (final MutationDeclaration aDecl : aAnalysis.declarations ())
      for (final DeclarationVariant aDV : _getAllVariants (aDecl))
      {
        final Document aCopy = (Document) aBaseDoc.cloneNode (true);
        // The context of the recompute is resolved before the variant changes the structure
        final Node aContext = aDecl.hasRecompute () ? aDecl.getRecompute ().resolveContext (aCopy) : null;
        aDV.variant ().apply (aDV.target ().getLocator ().resolve (aCopy));
        final ICommonsList <String> aRecomputed = _recompute (aDecl, aContext, aXPath31);
        aConsumer.accept (new MutationResult (++nIndex,
                                              false,
                                              new CommonsArrayList <> (new MutationResult.AppliedMutation (aDecl,
                                                                                                           aDV.variantIndex (),
                                                                                                           aDV.variant ()
                                                                                                              .getName (),
                                                                                                           aDV.variant ()
                                                                                                              .isKnownInvalid (),
                                                                                                           aRecomputed)),
                                              aCopy));
      }
    return nIndex;
  }

  private static <EX extends Exception> long _generateCombined (@NonNull final XmlPermAnalysis aAnalysis,
                                                                @Nullable final IXPathEvaluator aXPath31,
                                                                @NonNull final IThrowingConsumer <? super MutationResult, EX> aConsumer) throws EX
  {
    final Document aBaseDoc = aAnalysis.getDocument ();
    final ICommonsList <MutationDeclaration> aDecls = new CommonsArrayList <> ();
    final ICommonsList <ICommonsList <DeclarationVariant>> aAllVariants = new CommonsArrayList <> ();
    for (final MutationDeclaration aDecl : aAnalysis.declarations ())
    {
      final ICommonsList <DeclarationVariant> aVariants = _getAllVariants (aDecl);
      // Declarations without variants (only warnings) do not take part
      if (aVariants.isNotEmpty ())
      {
        aDecls.add (aDecl);
        aAllVariants.add (aVariants);
      }
    }
    if (aDecls.isEmpty ())
      return 0;

    // Odometer over all variant combinations; the last declaration changes fastest
    final int nDecls = aDecls.size ();
    final int [] aPos = new int [nDecls];
    int nIndex = 0;
    while (true)
    {
      final Document aCopy = (Document) aBaseDoc.cloneNode (true);

      // Resolve all targets before the first mutation changes the structure
      final ICommonsList <MutationTarget> aTargets = new CommonsArrayList <> (nDecls);
      final ICommonsList <Node> aContexts = new CommonsArrayList <> (nDecls);
      for (int i = 0; i < nDecls; ++i)
      {
        aTargets.add (aAllVariants.get (i).get (aPos[i]).target ().getLocator ().resolve (aCopy));
        aContexts.add (aDecls.get (i).hasRecompute () ? aDecls.get (i).getRecompute ().resolveContext (aCopy) : null);
      }

      for (int i = 0; i < nDecls; ++i)
        aAllVariants.get (i).get (aPos[i]).variant ().apply (aTargets.get (i));
      // Recompute after all variants were applied, in the order of the declarations
      final ICommonsList <MutationResult.AppliedMutation> aApplied = new CommonsArrayList <> (nDecls);
      for (int i = 0; i < nDecls; ++i)
      {
        final DeclarationVariant aDV = aAllVariants.get (i).get (aPos[i]);
        aApplied.add (new MutationResult.AppliedMutation (aDecls.get (i),
                                                          aDV.variantIndex (),
                                                          aDV.variant ().getName (),
                                                          aDV.variant ().isKnownInvalid (),
                                                          _recompute (aDecls.get (i), aContexts.get (i), aXPath31)));
      }
      aConsumer.accept (new MutationResult (++nIndex, true, aApplied, aCopy));

      // Advance
      int i = nDecls - 1;
      while (i >= 0)
      {
        aPos[i]++;
        if (aPos[i] < aAllVariants.get (i).size ())
          break;
        aPos[i] = 0;
        i--;
      }
      if (i < 0)
        break;
    }
    return nIndex;
  }

  /**
   * Generate all documents of an analysis and pass them one by one to a consumer. Only one document
   * is created at a time, so memory usage does not depend on the number of documents unless the
   * consumer keeps them.
   *
   * @param <EX>
   *        The exception type the consumer may throw.
   * @param aAnalysis
   *        The analysis created by this engine. May not be <code>null</code> and must not contain
   *        errors.
   * @param aConsumer
   *        The consumer of the generated documents. May not be <code>null</code>.
   * @return The number of generated documents.
   * @throws EX
   *         if the consumer throws it. Generation stops in that case.
   * @throws IllegalArgumentException
   *         if the analysis contains errors
   */
  public <EX extends Exception> long generate (@NonNull final XmlPermAnalysis aAnalysis,
                                               @NonNull final IThrowingConsumer <? super MutationResult, EX> aConsumer) throws EX
  {
    ValueEnforcer.notNull (aAnalysis, "Analysis");
    ValueEnforcer.notNull (aConsumer, "Consumer");
    ValueEnforcer.isFalse (aAnalysis.hasErrors (), "The analysis contains errors");

    final IXPathEvaluator aXPath31 = aAnalysis.getXPathVersion () == EXPathVersion.XPATH_31 ? m_aSettings.getXPath31Evaluator () : null;
    return m_aSettings.isCombine () ? _generateCombined (aAnalysis, aXPath31, aConsumer)
                                    : _generateSingle (aAnalysis, aXPath31, aConsumer);
  }

  /**
   * Analyse a document and generate all mutated documents into a list. This is a convenience method
   * for small inputs and tests.
   *
   * @param aXML
   *        The XML document. May not be <code>null</code>.
   * @param sResourceID
   *        The resource ID for error locations. May be <code>null</code>.
   * @return The generated documents. Never <code>null</code>.
   * @throws IllegalArgumentException
   *         if the analysis contains errors
   */
  @NonNull
  public ICommonsList <MutationResult> generateAll (final byte @NonNull [] aXML, @Nullable final String sResourceID)
  {
    final XmlPermAnalysis aAnalysis = analyze (aXML, sResourceID);
    if (aAnalysis.hasErrors ())
      throw new IllegalArgumentException ("The analysis of '" + sResourceID + "' failed: " + aAnalysis.getErrorList ());
    final ICommonsList <MutationResult> ret = new CommonsArrayList <> ();
    generate (aAnalysis, ret::add);
    return ret;
  }
}
