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
package com.helger.xmlperm.schematron.coverage;

import java.math.BigDecimal;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.w3c.dom.ProcessingInstruction;
import org.w3c.dom.Text;

import com.helger.annotation.concurrent.ThreadSafe;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.location.SimpleLocation;
import com.helger.base.string.StringHex;
import com.helger.base.string.StringHelper;
import com.helger.base.string.StringImplode;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.CommonsHashSet;
import com.helger.collection.commons.CommonsLinkedHashMap;
import com.helger.collection.commons.CommonsLinkedHashSet;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsMap;
import com.helger.collection.commons.ICommonsOrderedMap;
import com.helger.collection.commons.ICommonsOrderedSet;
import com.helger.collection.commons.ICommonsSet;
import com.helger.diagnostics.error.SingleError;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.phoxtrot.xsd.EXsdUse;
import com.helger.phoxtrot.xsd.IXsdTypeDefinitionView;
import com.helger.phoxtrot.xsd.XsdAssessment;
import com.helger.phoxtrot.xsd.XsdAttributeUseView;
import com.helger.phoxtrot.xsd.XsdComplexTypeView;
import com.helger.phoxtrot.xsd.XsdElementView;
import com.helger.phoxtrot.xsd.XsdName;
import com.helger.phoxtrot.xsd.XsdNodeType;
import com.helger.phoxtrot.xsd.XsdSchema;
import com.helger.phoxtrot.xsd.XsdUnsupportedException;
import com.helger.phoxtrot.xsd.XsdValidationOptions;
import com.helger.schematron.model.PSAssertReport;
import com.helger.schematron.model.PSNS;
import com.helger.schematron.model.PSPattern;
import com.helger.schematron.model.PSRule;
import com.helger.schematron.model.PSSchema;
import com.helger.xmlperm.api.IXPathDocumentEvaluator;
import com.helger.xmlperm.api.MutationParameters;
import com.helger.xmlperm.core.CXmlPerm;
import com.helger.xmlperm.core.DeclarationParser;
import com.helger.xmlperm.core.MutationDeclaration;
import com.helger.xmlperm.core.MutationResult;
import com.helger.xmlperm.core.XmlPermAnalysis;
import com.helger.xmlperm.core.XmlPermDomHelper;
import com.helger.xmlperm.core.XmlPermEngine;
import com.helger.xmlperm.core.XmlPermSerializer;
import com.helger.xmlperm.core.XmlPermSettings;
import com.helger.xmlperm.core.mutator.DuplicateMutator;
import com.helger.xmlperm.core.mutator.EmptyMutator;
import com.helger.xmlperm.core.mutator.InsertMutator;
import com.helger.xmlperm.core.mutator.RemoveMutator;
import com.helger.xmlperm.core.mutator.ValuesMutator;
import com.helger.xmlperm.coverage.XmlPermCoverageGenerator;
import com.helger.xmlperm.coverage.XmlPermCoverageResult;
import com.helger.xmlperm.schematron.SchematronCheckResult;
import com.helger.xmlperm.schematron.XmlPermSchematronValidator;
import com.helger.xmlperm.xsd.EXsdVerdict;
import com.helger.xmlperm.xsd.XmlPermXPath31Evaluator;
import com.helger.xmlperm.xsd.XmlPermXsdInstanceBuilder;
import com.helger.xmlperm.xsd.XmlPermXsdTypeSource;
import com.helger.xmlperm.xsd.XmlPermXsdValidator;

/**
 * Creates the mutation declarations that cover the rules of a Schematron for an instance, on top of
 * the XML Schema coverage ({@link XmlPermCoverageGenerator}). An XML Schema is required: the
 * Schematron expects schema-valid input, and mutations that the XML Schema coverage already creates
 * are not created a second time.
 * <ol>
 * <li>The XML Schema coverage of the instance is created.</li>
 * <li>The Schematron is applied to the instance; rules that already fire are not claimed.</li>
 * <li>For every assertion whose rule context matches a node of the instance and whose test has one of
 * the supported forms ({@link SchematronTestShape}), mutations are derived that must fire it (or, for
 * the valid codes of a code list, must not fire it).</li>
 * <li>Every document of these mutations is created and validated: a schema-invalid document gets no
 * Schematron claim, and a claim is only kept if the Schematron confirms it.</li>
 * <li>A confirmed document that is byte-identical to a document of the XML Schema coverage becomes a
 * claim of that declaration (split with <code>variants</code> where its variants differ); the others
 * become new declarations <code>sch-coverage-n</code>.</li>
 * </ol>
 * The result names the coverage of every assertion, including the gaps.
 *
 * @author Philip Helger
 */
@ThreadSafe
public final class XmlPermSchematronCoverageGenerator
{
  /**
   * A claim about a document.
   *
   * @param id
   *        The rule ID.
   * @param fire
   *        <code>true</code> if the rule must fire, <code>false</code> if it must not fire.
   */
  private record Claim (@NonNull String id, boolean fire)
  {}

  /**
   * A key with a value of a declaration.
   *
   * @param key
   *        The key.
   * @param value
   *        The value.
   */
  private record Param (@NonNull String key, @NonNull String value)
  {}

  /**
   * A mutation derived from an assertion.
   *
   * @param index
   *        The 0-based index, also used in the temporary ID.
   * @param assertIndex
   *        The index of the assertion in the result list.
   * @param claim
   *        What the Schematron must say about its documents.
   * @param anchor
   *        The element the declaration is placed before.
   * @param data
   *        The declaration without ID.
   */
  private record Candidate (int index, int assertIndex, @NonNull Claim claim, @NonNull Element anchor, @NonNull String data)
  {}

  /**
   * A created document.
   *
   * @param variantName
   *        The name of the variant.
   * @param hash
   *        The hash of the bytes.
   * @param valid
   *        <code>false</code> if the XML Schema rejects it.
   * @param fired
   *        The fired rule IDs, <code>null</code> if not checked.
   */
  private record Outcome (@NonNull String variantName, @NonNull String hash, boolean valid, @Nullable ICommonsSet <String> fired)
  {}

  /**
   * An assertion while it is analysed.
   */
  private static final class AssertState
  {
    private final PSAssertReport m_aAssert;
    private final String m_sContext;
    private ESchematronCoverageStatus m_eStatus;
    private String m_sDetail;
    private int m_nDocuments;
    private boolean m_bAnyValid;
    /** <code>true</code> if the candidates are derived from a part of a compound test - a guess */
    private boolean m_bFromCompound;

    AssertState (@NonNull final PSAssertReport aAssert, @NonNull final String sContext)
    {
      m_aAssert = aAssert;
      m_sContext = sContext;
    }
  }

  private static final String TEMP_ID_PREFIX = "sch-candidate-";
  private static final int MAX_CODES = 10;
  /** The maximum number of elements tried as input of an equation */
  private static final int MAX_EQUATION_INPUTS = 2000;
  private static final Pattern XPATH_VERSION_KEY = Pattern.compile ("(^|\\s)" + CXmlPerm.KEY_XPATH_VERSION + "\\s*=\\s*(\"[^\"]*\"|'[^']*')");
  private static final Pattern NUMBER = Pattern.compile ("-?\\d+(\\.\\d+)?");
  /** A prefixed name outside of string literals - not an axis (<code>child::</code>) */
  private static final Pattern PREFIXED_NAME = Pattern.compile ("(?<![\\w.\\-])([A-Za-z_][\\w.\\-]*):(?!:)([A-Za-z_][\\w.\\-]*)");
  private static final Map <String, String> BUILTIN_PREFIXES = Map.of ("xs",
                                                                       "http://www.w3.org/2001/XMLSchema",
                                                                       "fn",
                                                                       "http://www.w3.org/2005/xpath-functions",
                                                                       "math",
                                                                       "http://www.w3.org/2005/xpath-functions/math");
  /** The largest limit of a count test - one more element than that is created */
  private static final int MAX_COUNT_LIMIT = 1000;
  /** The largest limit of a decimals test - one more decimal than that is created */
  private static final int MAX_DECIMALS_LIMIT = 100;
  private static final String ID_PREFIX = "sch-coverage-";
  private static final String XSD_COVERAGE_ID_PREFIX = "coverage-";
  private static final Pattern ID_KEY = Pattern.compile ("(^|\\s)id\\s*=\\s*(\"[^\"]*\"|'[^']*')");

  private final XsdSchema m_aSchema;
  private final XmlPermCoverageGenerator m_aXsdGenerator;
  private final ICommonsList <PSSchema> m_aRules;
  private final XmlPermSchematronValidator m_aSchValidator;
  private final XmlPermXPath31Evaluator m_aXPath31 = new XmlPermXPath31Evaluator ();

  /**
   * Constructor
   *
   * @param aSchema
   *        The compiled XML Schema, compiled with the documentation kept. May not be
   *        <code>null</code>.
   * @param aSchemaNames
   *        The names of the schema files for the <code>generated-from</code> key. May not be
   *        <code>null</code>.
   * @param aRules
   *        The preprocessed Schematrons to analyse (see {@link XmlPermSchematronRules}). May neither
   *        be <code>null</code> nor empty.
   * @param aSchValidator
   *        The validator with the same Schematrons, used to confirm the claims. May not be
   *        <code>null</code>.
   */
  public XmlPermSchematronCoverageGenerator (@NonNull final XsdSchema aSchema,
                                             @NonNull final List <String> aSchemaNames,
                                             @NonNull final List <PSSchema> aRules,
                                             @NonNull final XmlPermSchematronValidator aSchValidator)
  {
    ValueEnforcer.notNull (aSchema, "Schema");
    ValueEnforcer.notEmptyNoNullValue (aRules, "Rules");
    ValueEnforcer.notNull (aSchValidator, "SchValidator");
    m_aSchema = aSchema;
    m_aXsdGenerator = new XmlPermCoverageGenerator (aSchema, aSchemaNames);
    m_aRules = new CommonsArrayList <> (aRules);
    m_aSchValidator = aSchValidator;
  }

  private static boolean _isWritable (@NonNull final String sValue)
  {
    return !(sValue.indexOf ('"') >= 0 && sValue.indexOf ('\'') >= 0) && !sValue.contains ("?>");
  }

  private static void _appendKey (@NonNull final StringBuilder aSB, @NonNull final String sKey, @NonNull final String sValue)
  {
    final char cQuote = sValue.indexOf ('"') >= 0 ? '\'' : '"';
    aSB.append (' ').append (sKey).append ('=').append (cQuote).append (sValue).append (cQuote);
  }

  @NonNull
  private static String _getHash (final byte @NonNull [] aBytes)
  {
    try
    {
      return StringHex.getHexEncoded (MessageDigest.getInstance ("SHA-256").digest (aBytes));
    }
    catch (final NoSuchAlgorithmException ex)
    {
      throw new IllegalStateException ("SHA-256 is not available", ex);
    }
  }

  @NonNull
  private static String _getMessage (@NonNull final PSAssertReport aAssert)
  {
    final StringBuilder aSB = new StringBuilder ();
    for (final Object aContent : aAssert.getAllContentElements ())
      if (aContent instanceof final String sText)
        aSB.append (sText);
    // Also non-breaking and other Unicode spaces
    return aSB.toString ().replaceAll ("[\\s\\p{Z}]+", " ").trim ();
  }

  /**
   * @return <code>true</code> if the attribute name can be resolved at a declaration directly before
   *         its element.
   */
  private static boolean _isAttributeNameResolvable (@NonNull final Attr aAttr)
  {
    final String sNamespaceUri = aAttr.getNamespaceURI ();
    if (sNamespaceUri == null || sNamespaceUri.isEmpty ())
      return true;
    final Node aParent = aAttr.getOwnerElement ().getParentNode ();
    return aParent instanceof final Element aParentElement &&
           sNamespaceUri.equals (aParentElement.lookupNamespaceURI (aAttr.getPrefix ()));
  }

  /**
   * @return The node if it has character content that a value mutator can replace: an attribute or
   *         an element without child elements; else <code>null</code>.
   */
  @Nullable
  private static Node _getValueTarget (@NonNull final ICommonsList <Node> aNodes)
  {
    if (aNodes.size () != 1)
      return null;
    final Node aNode = aNodes.getFirstOrNull ();
    if (aNode instanceof Attr)
      return aNode;
    if (aNode instanceof final Element aElement && !XmlPermDomHelper.hasChildElements (aElement))
      return aElement;
    return null;
  }

  @NonNull
  private static String _getValue (@NonNull final Node aNode)
  {
    return aNode.getTextContent ().trim ();
  }

  /**
   * Add a candidate for a target node, if a declaration can address it.
   */
  private static void _addCandidate (@NonNull final ICommonsList <Candidate> aCandidates,
                                     final int nAssertIndex,
                                     @NonNull final Claim aClaim,
                                     @NonNull final Node aTarget,
                                     @NonNull final String sMutator,
                                     @NonNull final ICommonsList <Param> aParams)
  {
    final StringBuilder aSB = new StringBuilder ();
    aSB.append (CXmlPerm.KEY_MUTATOR).append ("=\"").append (sMutator).append ('"');
    final Element aAnchor;
    if (aTarget instanceof final Attr aAttr)
    {
      if (!_isAttributeNameResolvable (aAttr))
        return;
      aAnchor = aAttr.getOwnerElement ();
      aSB.append (' ').append (CXmlPerm.KEY_ATTRIBUTE).append ("=\"").append (aAttr.getName ()).append ('"');
    }
    else
      if (aTarget instanceof final Element aElement)
        aAnchor = aElement;
      else
        return;
    for (final Param aParam : aParams)
    {
      if (!_isWritable (aParam.value ()))
        return;
      _appendKey (aSB, aParam.key (), aParam.value ());
    }
    aCandidates.add (new Candidate (aCandidates.size (), nAssertIndex, aClaim, aAnchor, aSB.toString ()));
  }

  /**
   * @return The separator for the codes: one that no code contains, <code>null</code> if there is
   *         none.
   */
  @Nullable
  private static String _getCodeSeparator (@NonNull final ICommonsList <String> aCodes)
  {
    for (final String sCandidate : new String [] { ",", "|", ";", "#", "~" })
      if (aCodes.containsNone (x -> x.contains (sCandidate)))
        return sCandidate;
    return null;
  }

  /**
   * Derive the candidates of an assertion with a recognised test form at its context node.
   */
  private static void _addCandidatesOfShape (@NonNull final ICommonsList <Candidate> aCandidates,
                                             final int nAssertIndex,
                                             @NonNull final String sID,
                                             @NonNull final SchematronTestShape aShape,
                                             @NonNull final Node aContext,
                                             @NonNull final ICommonsList <Node> aNodes)
  {
    final Claim aFire = new Claim (sID, true);
    final Claim aNotFire = new Claim (sID, false);
    final Element aRoot = aContext.getOwnerDocument () == null ? null : aContext.getOwnerDocument ().getDocumentElement ();
    switch (aShape.kind ())
    {
      case EXISTS, NOT_EMPTY:
      {
        if (aNodes.size () != 1)
          break;
        final Node aTarget = aNodes.getFirstOrNull ();
        if (aShape.kind () == SchematronTestShape.EKind.NOT_EMPTY && _getValueTarget (aNodes) != null)
          _addCandidate (aCandidates, nAssertIndex, aFire, aTarget, EmptyMutator.NAME, new CommonsArrayList <> ());
        // The node or one of its ancestors below the context node removed
        if (aTarget instanceof Attr)
          _addCandidate (aCandidates, nAssertIndex, aFire, aTarget, RemoveMutator.NAME, new CommonsArrayList <> ());
        else
          for (Node aNode = aTarget; aNode instanceof Element && aNode != aContext && aNode != aRoot; aNode = aNode.getParentNode ())
            _addCandidate (aCandidates, nAssertIndex, aFire, aNode, RemoveMutator.NAME, new CommonsArrayList <> ());
        break;
      }
      case COUNT:
      {
        if (aNodes.isEmpty () || !(aNodes.getFirstOrNull () instanceof final Element aFirst) || aFirst == aRoot)
          break;
        final int nCount = aNodes.size ();
        final int nLimit = Integer.parseInt (aShape.number ());
        final ICommonsList <Integer> aWanted = new CommonsArrayList <> ();
        switch (aShape.operator ())
        {
          case "<=" -> aWanted.add (Integer.valueOf (nLimit + 1));
          case "<" -> aWanted.add (Integer.valueOf (nLimit));
          default ->
          {
            aWanted.add (Integer.valueOf (nLimit + 1));
            if (nLimit > 0)
              aWanted.add (Integer.valueOf (nLimit - 1));
          }
        }
        for (final Integer aWantedCount : aWanted)
        {
          final int nWanted = aWantedCount.intValue ();
          if (nWanted > nCount)
            _addCandidate (aCandidates,
                           nAssertIndex,
                           aFire,
                           aFirst,
                           DuplicateMutator.NAME,
                           new CommonsArrayList <> (new Param (DuplicateMutator.PARAM_COUNT, Integer.toString (nWanted - nCount))));
          else
            if (nWanted == nCount - 1)
              _addCandidate (aCandidates, nAssertIndex, aFire, aFirst, RemoveMutator.NAME, new CommonsArrayList <> ());
        }
        break;
      }
      case DECIMALS:
      {
        final Node aTarget = _getValueTarget (aNodes);
        if (aTarget == null)
          break;
        final int nWanted = Integer.parseInt (aShape.number ()) + ("<=".equals (aShape.operator ()) ? 1 : 0);
        final String sValue = _getValue (aTarget);
        final int nDot = sValue.indexOf ('.');
        final int nCurrent = nDot < 0 ? 0 : sValue.length () - nDot - 1;
        if (nWanted <= nCurrent)
          break;
        // Trailing zeros: the value stays the same, only the lexical form changes
        final String sNewValue = (nDot < 0 ? sValue + "." : sValue) + "0".repeat (nWanted - nCurrent);
        _addCandidate (aCandidates,
                       nAssertIndex,
                       aFire,
                       aTarget,
                       ValuesMutator.NAME,
                       new CommonsArrayList <> (new Param (ValuesMutator.PARAM_VALUES, sNewValue)));
        break;
      }
      case COMPARISON:
      {
        final Node aTarget = _getValueTarget (aNodes);
        if (aTarget == null)
          break;
        final BigDecimal aLimit = new BigDecimal (aShape.number ());
        final BigDecimal aViolating;
        final BigDecimal aBoundary;
        switch (aShape.operator ())
        {
          case ">=" ->
          {
            aViolating = aLimit.subtract (BigDecimal.ONE);
            aBoundary = aLimit;
          }
          case ">" ->
          {
            aViolating = aLimit;
            aBoundary = aLimit.add (BigDecimal.ONE);
          }
          case "<=" ->
          {
            aViolating = aLimit.add (BigDecimal.ONE);
            aBoundary = aLimit;
          }
          default ->
          {
            aViolating = aLimit;
            aBoundary = aLimit.subtract (BigDecimal.ONE);
          }
        }
        _addCandidate (aCandidates,
                       nAssertIndex,
                       aFire,
                       aTarget,
                       ValuesMutator.NAME,
                       new CommonsArrayList <> (new Param (ValuesMutator.PARAM_VALUES, aViolating.toPlainString ())));
        _addCandidate (aCandidates,
                       nAssertIndex,
                       aNotFire,
                       aTarget,
                       ValuesMutator.NAME,
                       new CommonsArrayList <> (new Param (ValuesMutator.PARAM_VALUES, aBoundary.toPlainString ())));
        break;
      }
      case ABSENT:
        // Handled by _addAbsenceCandidates
        break;
      case CODE_LIST:
      {
        final Node aTarget = _getValueTarget (aNodes);
        if (aTarget == null)
          break;
        // The code list comes from the Schematron, not from the XML Schema: the values mutator, which
        // claims nothing about the XML Schema
        final String sCurrent = _getValue (aTarget);
        final ICommonsList <String> aCodes = aShape.codes ();
        final ICommonsOrderedSet <String> aValid = new CommonsLinkedHashSet <> ();
        // The first, the last and codes in between, at most MAX_CODES
        final int nStep = Math.max (1, (aCodes.size () + MAX_CODES - 1) / MAX_CODES);
        for (int i = 0; i < aCodes.size (); i += nStep)
          aValid.add (aCodes.get (i));
        aValid.add (aCodes.getLastOrNull ());
        aValid.remove (sCurrent);
        final ICommonsOrderedSet <String> aInvalid = new CommonsLinkedHashSet <> ();
        final String sBase = aCodes.contains (sCurrent) || aCodes.isEmpty () ? sCurrent : aCodes.getFirstOrNull ();
        if (!sBase.isEmpty ())
        {
          aInvalid.add (sBase.toLowerCase (Locale.ROOT));
          aInvalid.add (sBase.toUpperCase (Locale.ROOT));
          aInvalid.add (sBase.substring (0, sBase.length () - 1) + (sBase.charAt (sBase.length () - 1) == 'X' ? 'Y' : 'X'));
          if (sBase.length () > 1)
            aInvalid.add (sBase.substring (0, sBase.length () - 1));
          aInvalid.add (sBase + "X");
        }
        aInvalid.add ("XXX-INVALID");
        aInvalid.removeIf (aCodes::contains);
        for (final boolean bValid : new boolean [] { true, false })
        {
          final ICommonsList <String> aValues = new CommonsArrayList <> (bValid ? aValid : aInvalid);
          final String sSeparator = _getCodeSeparator (aValues);
          if (aValues.isEmpty () || sSeparator == null)
            continue;
          final ICommonsList <Param> aParams = new CommonsArrayList <> ();
          aParams.add (new Param (ValuesMutator.PARAM_VALUES, StringImplode.imploder ().source (aValues).separator (sSeparator + " ").build ()));
          if (!ValuesMutator.DEFAULT_SEPARATOR.equals (sSeparator))
            aParams.add (new Param (ValuesMutator.PARAM_SEPARATOR, sSeparator));
          _addCandidate (aCandidates, nAssertIndex, bValid ? aNotFire : aFire, aTarget, ValuesMutator.NAME, aParams);
        }
        _addCandidate (aCandidates, nAssertIndex, aFire, aTarget, EmptyMutator.NAME, new CommonsArrayList <> ());
        break;
      }
    }
  }

  /**
   * @return The largest supported limit of the test, or -1 if the test has no limit that creates
   *         content of its size.
   */
  private static int _getMaxLimit (final SchematronTestShape.@NonNull EKind eKind)
  {
    return switch (eKind)
    {
      case COUNT -> MAX_COUNT_LIMIT;
      case DECIMALS -> MAX_DECIMALS_LIMIT;
      default -> -1;
    };
  }

  /**
   * @return <code>true</code> if the limit of a count or decimals test is too large to create the
   *         content that violates it.
   */
  private static boolean _isLimitTooLarge (@NonNull final SchematronTestShape aShape)
  {
    final int nMax = _getMaxLimit (aShape.kind ());
    if (nMax < 0)
      return false;
    // The number consists of digits only; more than 9 digits may not fit into an int
    final String sNumber = aShape.number ();
    return sNumber.length () > 9 || Integer.parseInt (sNumber) > nMax;
  }

  /**
   * Warn about Schematrons without assertions and about IDs used by more than one assertion: fired
   * rules are compared by ID, so a claim of such an ID does not tell which of them fired.
   */
  private static void _warnAboutRules (@NonNull final ICommonsList <AssertState> aAsserts,
                                       @Nullable final String sResourceID,
                                       @NonNull final ErrorList aErrors)
  {
    if (aAsserts.isEmpty ())
    {
      aErrors.add (SingleError.builderWarn ()
                              .errorLocation (new SimpleLocation (sResourceID))
                              .errorText ("The Schematrons contain no assertions or reports - nothing can be covered")
                              .build ());
      return;
    }
    final ICommonsSet <String> aSeen = new CommonsHashSet <> ();
    final ICommonsOrderedSet <String> aDuplicates = new CommonsLinkedHashSet <> ();
    for (final AssertState aState : aAsserts)
    {
      final String sID = aState.m_aAssert.getID ();
      if (sID != null && !aSeen.add (sID))
        aDuplicates.add (sID);
    }
    if (aDuplicates.isNotEmpty ())
      aErrors.add (SingleError.builderWarn ()
                              .errorLocation (new SimpleLocation (sResourceID))
                              .errorText ("The Schematron rule ID(s) " +
                                          aDuplicates +
                                          " are used by more than one assertion or report - a claim of such an ID does not tell which of them fired")
                              .build ());
  }

  @NonNull
  private static Map <String, String> _getNamespaces (@NonNull final PSSchema aRules)
  {
    final ICommonsMap <String, String> ret = new CommonsHashMap <> ();
    for (final PSNS aNS : aRules.getAllNSs ())
      ret.put (aNS.getPrefix (), aNS.getUri ());
    return ret;
  }

  @Nullable
  private static Element _getElementByPath (@NonNull final Document aDoc, @NonNull final List <Integer> aPath)
  {
    Node aCurrent = aDoc;
    for (final Integer aIndex : aPath)
    {
      final ICommonsList <Element> aChildren = XmlPermDomHelper.getChildElements (aCurrent);
      if (aIndex.intValue () >= aChildren.size ())
        return null;
      aCurrent = aChildren.get (aIndex.intValue ());
    }
    return (Element) aCurrent;
  }

  @Nullable
  private static BigDecimal _getNumber (@Nullable final String sValue)
  {
    if (sValue == null || !NUMBER.matcher (sValue.trim ()).matches ())
      return null;
    return new BigDecimal (sValue.trim ());
  }

  /**
   * @return The name of an element as an XPath step at the place of a declaration: unprefixed in the
   *         default namespace in scope, else with the prefix in scope, else as EQName - with a
   *         position if same-named siblings exist.
   */
  @NonNull
  private static String _getStep (@NonNull final Element aElement, @NonNull final Element aScope)
  {
    final String sNamespace = aElement.getNamespaceURI () == null ? "" : aElement.getNamespaceURI ();
    final String sLocal = aElement.getLocalName ();
    final String sDefault = aScope.lookupNamespaceURI (null);
    final String sName;
    if (sNamespace.isEmpty ())
      sName = sDefault == null || sDefault.isEmpty () ? sLocal : "Q{}" + sLocal;
    else
      if (sNamespace.equals (sDefault))
        sName = sLocal;
      else
        if (aScope.lookupPrefix (sNamespace) != null)
          sName = aScope.lookupPrefix (sNamespace) + ':' + sLocal;
        else
          sName = "Q{" + sNamespace + "}" + sLocal;
    int nPos = 0;
    int nCount = 0;
    if (aElement.getParentNode () != null)
      for (final Element aSibling : XmlPermDomHelper.getChildElements (aElement.getParentNode ()))
        if (sLocal.equals (aSibling.getLocalName ()) && sNamespace.equals (aSibling.getNamespaceURI () == null ? "" : aSibling.getNamespaceURI ()))
        {
          nCount++;
          if (aSibling == aElement)
            nPos = nCount;
        }
    return nCount > 1 ? sName + "[" + nPos + "]" : sName;
  }

  /**
   * @return The absolute path of a node (an element or the document) as written at the place of a
   *         declaration.
   */
  @NonNull
  private static String _getAbsolutePath (@NonNull final Node aNode, @NonNull final Element aScope)
  {
    if (!(aNode instanceof final Element aElement))
      return "/";
    final StringBuilder aSB = new StringBuilder ();
    for (Node aCur = aElement; aCur instanceof final Element aCurElement; aCur = aCur.getParentNode ())
      aSB.insert (0, "/" + _getStep (aCurElement, aScope));
    return aSB.toString ();
  }

  /**
   * Rewrite the prefixes of a Schematron expression for the place of a declaration: a prefix that is
   * bound to the same namespace there (or a built-in one like <code>xs</code> that is not bound
   * there) stays, the others become EQNames.
   *
   * @return The expression, or <code>null</code> if a prefix is not bound in the Schematron.
   */
  @Nullable
  private static String _getExpressionForScope (@NonNull final String sExpression,
                                                @NonNull final Map <String, String> aNamespaces,
                                                @NonNull final Element aScope)
  {
    final StringBuilder aSB = new StringBuilder ();
    char cQuote = 0;
    int nLiteralStart = 0;
    // Only the parts outside of string literals are rewritten
    final ICommonsList <String []> aParts = new CommonsArrayList <> ();
    for (int i = 0; i < sExpression.length (); ++i)
    {
      final char c = sExpression.charAt (i);
      if (cQuote != 0)
      {
        if (c == cQuote)
        {
          aParts.add (new String [] { sExpression.substring (nLiteralStart, i + 1), "literal" });
          nLiteralStart = i + 1;
          cQuote = 0;
        }
      }
      else
        if (c == '\'' || c == '"')
        {
          aParts.add (new String [] { sExpression.substring (nLiteralStart, i), "code" });
          nLiteralStart = i;
          cQuote = c;
        }
    }
    aParts.add (new String [] { sExpression.substring (nLiteralStart), cQuote != 0 ? "literal" : "code" });
    for (final String [] aPart : aParts)
    {
      if ("literal".equals (aPart[1]))
      {
        aSB.append (aPart[0]);
        continue;
      }
      final Matcher aMatcher = PREFIXED_NAME.matcher (aPart[0]);
      int nLast = 0;
      while (aMatcher.find ())
      {
        final String sPrefix = aMatcher.group (1);
        String sUri = aNamespaces.get (sPrefix);
        if (sUri == null)
          sUri = BUILTIN_PREFIXES.get (sPrefix);
        if (sUri == null)
          return null;
        final String sInScope = aScope.lookupNamespaceURI (sPrefix);
        final boolean bKeep = sUri.equals (sInScope) || (sInScope == null && sUri.equals (BUILTIN_PREFIXES.get (sPrefix)));
        aSB.append (aPart[0], nLast, aMatcher.start ());
        aSB.append (bKeep ? aMatcher.group () : "Q{" + sUri + "}" + aMatcher.group (2));
        nLast = aMatcher.end ();
      }
      aSB.append (aPart[0].substring (nLast));
    }
    return aSB.toString ();
  }

  /**
   * Derive the candidates of an arithmetic rule with an equation <code>p = expression</code>: the
   * branch whose equation holds for the instance, the first numeric value whose change changes the
   * expression (found by trying), and two documents with that value increased by one - as it is (the
   * rule must fire), and with <code>p</code> recomputed from the expression (it must not fire).
   *
   * @return <code>null</code> if candidates were added, else the reason why not.
   */
  @Nullable
  private String _addEquationCandidates (@NonNull final ICommonsList <Candidate> aCandidates,
                                         final int nAssertIndex,
                                         @NonNull final String sID,
                                         @NonNull final ICommonsList <SchematronEquation> aEquations,
                                         @NonNull final Node aContext,
                                         @NonNull final Document aBase,
                                         @NonNull final IXPathDocumentEvaluator aEvaluator,
                                         @NonNull final ProcessingInstruction aDummyPi,
                                         @NonNull final Map <String, String> aNamespaces)
  {
    final ICommonsList <String> aIgnored = new CommonsArrayList <> ();
    for (final SchematronEquation aEquation : aEquations)
    {
      // The branch whose equation holds: the computed value exists once and equals the expression
      final List <Node> aResults = aEvaluator.selectNodes (aEquation.path (), aContext, aDummyPi, aNamespaces, aIgnored::add);
      if (aResults == null || aResults.size () != 1 || !(aResults.get (0) instanceof final Element aResult))
        continue;
      final BigDecimal aValue = _getNumber (aResult.getTextContent ());
      final BigDecimal aComputed = _getNumber (aEvaluator.evaluateString (aEquation.expression (),
                                                                          aContext,
                                                                          aDummyPi,
                                                                          aNamespaces,
                                                                          aIgnored::add));
      if (aValue == null || aComputed == null || aValue.compareTo (aComputed) != 0)
        continue;

      // The first numeric value whose change changes the expression
      final List <Integer> aContextPath = aContext instanceof final Element aContextElement ? XmlPermDomHelper.getElementPath (aContextElement)
                                                                                         : null;
      final NodeList aAll = aBase.getElementsByTagNameNS ("*", "*");
      for (int i = 0; i < aAll.getLength () && i < MAX_EQUATION_INPUTS; ++i)
      {
        final Element aInput = (Element) aAll.item (i);
        final BigDecimal aOld = XmlPermDomHelper.getChildElements (aInput).isEmpty () && aInput != aResult ? _getNumber (aInput.getTextContent ())
                                                                                                          : null;
        if (aOld == null)
          continue;
        final String sNewValue = aOld.add (BigDecimal.ONE).toPlainString ();
        final Document aCopy = (Document) aBase.cloneNode (true);
        final Element aCopyInput = _getElementByPath (aCopy, XmlPermDomHelper.getElementPath (aInput));
        final Node aCopyContext = aContextPath == null ? aCopy : _getElementByPath (aCopy, aContextPath);
        if (aCopyInput == null || aCopyContext == null)
          continue;
        aCopyInput.setTextContent (sNewValue);
        final BigDecimal aChanged = _getNumber (m_aXPath31.createForDocument (aCopy)
                                                          .evaluateString (aEquation.expression (),
                                                                           aCopyContext,
                                                                           null,
                                                                           aNamespaces,
                                                                           aIgnored::add));
        if (aChanged == null || aChanged.compareTo (aComputed) == 0)
          continue;

        // The declaration is inserted before the input, so its parent is the scope of the expressions
        final Element aScope = (Element) aInput.getParentNode ();
        final String sExpression = _getExpressionForScope (aEquation.expression (), aNamespaces, aScope);
        if (sExpression == null)
          return "A prefix of the expression '" + aEquation.expression () + "' is not bound";
        final String sRecomputeValue = (aContext instanceof Element ? _getAbsolutePath (aContext, aScope) : "(/)") +
                                       " ! (" +
                                       sExpression +
                                       ")";
        final int nBefore = aCandidates.size ();
        _addCandidate (aCandidates,
                       nAssertIndex,
                       new Claim (sID, true),
                       aInput,
                       ValuesMutator.NAME,
                       new CommonsArrayList <> (new Param (ValuesMutator.PARAM_VALUES, sNewValue)));
        _addCandidate (aCandidates,
                       nAssertIndex,
                       new Claim (sID, false),
                       aInput,
                       ValuesMutator.NAME,
                       new CommonsArrayList <> (new Param (ValuesMutator.PARAM_VALUES, sNewValue),
                                                new Param (CXmlPerm.KEY_RECOMPUTE_XPATH, _getAbsolutePath (aResult, aScope)),
                                                new Param (CXmlPerm.KEY_RECOMPUTE_VALUE, sRecomputeValue)));
        return aCandidates.size () > nBefore ? null : "The declarations cannot be written";
      }
      return "No value was found whose change changes the expression '" + aEquation.expression () + "'";
    }
    return "No equation of the test holds for the instance";
  }

  /**
   * @return The governing XML Schema types of the elements of the instance by element position path,
   *         <code>null</code> if they are unknown.
   */
  @Nullable
  private Map <List <Integer>, IXsdTypeDefinitionView> _getElementTypes (@NonNull final Document aBase)
  {
    final XsdAssessment aAssessment;
    try
    {
      aAssessment = m_aSchema.assessText (XmlPermSerializer.getAsString (aBase), new XsdValidationOptions ());
    }
    catch (final XsdUnsupportedException ex)
    {
      return null;
    }
    final ICommonsMap <List <Integer>, IXsdTypeDefinitionView> ret = new CommonsHashMap <> ();
    for (final XsdNodeType aNodeType : aAssessment.nodeTypes ())
      if (!aNodeType.isAttribute ())
        ret.put (aNodeType.elementPath (), aNodeType.type ());
    return ret;
  }

  /**
   * @return The steps of a path, split at the slashes outside of parentheses.
   */
  @NonNull
  private static ICommonsList <String> _getSteps (@NonNull final String sPath)
  {
    final ICommonsList <String> ret = new CommonsArrayList <> ();
    int nDepth = 0;
    int nStart = 0;
    for (int i = 0; i < sPath.length (); ++i)
    {
      final char c = sPath.charAt (i);
      if (c == '(')
        nDepth++;
      else
        if (c == ')')
          nDepth--;
        else
          if (c == '/' && nDepth == 0)
          {
            ret.add (sPath.substring (nStart, i));
            nStart = i + 1;
          }
    }
    ret.add (sPath.substring (nStart));
    return ret;
  }

  /**
   * @return The name of a step of a Schematron path, <code>null</code> if its prefix is not bound.
   */
  @Nullable
  private static XsdName _getStepName (@NonNull final String sQName, @NonNull final Map <String, String> aNamespaces)
  {
    final int nColon = sQName.indexOf (':');
    if (nColon < 0)
      return new XsdName ("", sQName);
    final String sNamespace = aNamespaces.get (sQName.substring (0, nColon));
    return sNamespace == null ? null : new XsdName (sNamespace, sQName.substring (nColon + 1));
  }

  @NonNull
  private static XsdName _getXsdName (@NonNull final Element aElement)
  {
    return new XsdName (aElement.getNamespaceURI () == null ? "" : aElement.getNamespaceURI (), aElement.getLocalName ());
  }

  /**
   * Derive the candidate of an absence test <code>not(p)</code>: the deepest existing element of the
   * path gets the missing rest - built from the XML Schema with its required content - or the
   * missing attribute.
   *
   * @return <code>null</code> if a candidate was added, else the reason why not.
   */
  @Nullable
  private String _addAbsenceCandidates (@NonNull final ICommonsList <Candidate> aCandidates,
                                        final int nAssertIndex,
                                        @NonNull final String sID,
                                        @NonNull final String sPath,
                                        @NonNull final Node aContext,
                                        @NonNull final IXPathDocumentEvaluator aEvaluator,
                                        @NonNull final ProcessingInstruction aDummyPi,
                                        @NonNull final Map <String, String> aNamespaces,
                                        @Nullable final Map <List <Integer>, IXsdTypeDefinitionView> aTypes)
  {
    if (aTypes == null)
      return "The XML Schema types of the instance are unknown";
    final boolean bDescendant = sPath.startsWith ("//");
    final ICommonsList <String> aSteps = _getSteps (bDescendant ? sPath.substring (2) : sPath);
    XsdName aAttribute = null;
    String sAttribute = null;
    if (aSteps.getLastOrNull ().startsWith ("@"))
    {
      sAttribute = aSteps.removeLast ().substring (1);
      aAttribute = _getStepName (sAttribute, aNamespaces);
      if (aAttribute == null)
        return "The prefix of '" + sAttribute + "' is not bound";
    }
    // The alternative names of each element step
    final ICommonsList <ICommonsList <XsdName>> aNames = new CommonsArrayList <> ();
    for (final String sStep : aSteps)
    {
      final ICommonsList <XsdName> aAlternatives = new CommonsArrayList <> ();
      for (final String sName : StringHelper.getExploded ('|', sStep.replace ("(", "").replace (")", "")))
      {
        final XsdName aName = _getStepName (sName, aNamespaces);
        if (aName == null)
          return "The prefix of '" + sName + "' is not bound";
        aAlternatives.add (aName);
      }
      aNames.add (aAlternatives);
    }

    // The deepest existing element of the path
    int nExisting = 0;
    Node aAnchor = aContext;
    for (int k = aSteps.size (); k >= 1; --k)
    {
      final String sPrefix = (bDescendant ? "//" : "") + StringImplode.imploder ().source (aSteps.subList (0, k)).separator ("/").build ();
      final List <Node> aFound = aEvaluator.selectNodes (sPrefix, aContext, aDummyPi, aNamespaces, x -> {});
      if (aFound != null && !aFound.isEmpty ())
      {
        nExisting = k;
        aAnchor = aFound.get (0);
        break;
      }
    }
    if (nExisting == 0 && bDescendant)
      return "No element of the path '" + sPath + "' exists, so the place of the missing elements is unknown";
    if (!(aAnchor instanceof final Element aParent))
      return "The context of the path is no element";
    if (!(aTypes.get (XmlPermDomHelper.getElementPath (aParent)) instanceof final XsdComplexTypeView aParentType))
      return "The element '" + aParent.getTagName () + "' has no complex type";

    if (nExisting == aSteps.size ())
    {
      // All elements exist: the attribute is missing
      if (aAttribute == null)
        return "The path '" + sPath + "' exists";
      XsdAttributeUseView aUse = null;
      for (final XsdAttributeUseView aCur : aParentType.getAttributes ())
        if (aCur.name ().equals (aAttribute) && aCur.use () != EXsdUse.PROHIBITED)
          aUse = aCur;
      if (aUse == null || aUse.type () == null)
        return "The attribute '" + sAttribute + "' is not declared for the element '" + aParent.getTagName () + "'";
      final String sName = aAttribute.space ().isEmpty () ? aAttribute.local ()
                                                          : aParent.lookupPrefix (aAttribute.space ()) == null ? null
                                                                                                               : aParent.lookupPrefix (aAttribute.space ()) +
                                                                                                                 ':' +
                                                                                                                 aAttribute.local ();
      if (sName == null)
        return "The namespace of the attribute '" + sAttribute + "' is not in scope";
      final XmlPermXsdInstanceBuilder aBuilder = new XmlPermXsdInstanceBuilder (m_aSchema, aParent);
      final String sValue = aBuilder.getSampleValue (aUse.type (), aUse.fixedValue (), aUse.defaultValue ());
      if (sValue == null)
        return aBuilder.getError ();
      final int nBefore = aCandidates.size ();
      _addCandidate (aCandidates,
                     nAssertIndex,
                     new Claim (sID, true),
                     aParent,
                     InsertMutator.NAME,
                     new CommonsArrayList <> (new Param (CXmlPerm.KEY_ATTRIBUTE, sName), new Param (InsertMutator.PARAM_VALUE, sValue)));
      return aCandidates.size () > nBefore ? null : "The value '" + sValue + "' cannot be written into a declaration";
    }

    // The first missing element, with the rest of the path forced into it
    XsdElementView aDecl = null;
    for (final XsdName aName : aNames.get (nExisting))
      if (aDecl == null)
        aDecl = XmlPermXsdInstanceBuilder.findChildDeclaration (aParentType, aName);
    if (aDecl == null)
      return "The element '" + aSteps.get (nExisting) + "' is not declared in the content of '" + aParent.getTagName () + "'";
    final ICommonsList <XsdName> aForced = new CommonsArrayList <> ();
    for (int i = nExisting + 1; i < aNames.size (); ++i)
      aForced.add (aNames.get (i).getFirstOrNull ());

    // In the order of the content model: before the first child element that comes later
    final ICommonsList <XsdName> aOrder = XmlPermXsdInstanceBuilder.getChildElementOrder (aParentType);
    final int nIndex = aOrder.indexOf (aDecl.getName ());
    Element aNext = null;
    Element aLast = null;
    for (Node aChild = aParent.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
      if (aChild instanceof final Element aChildElement)
      {
        aLast = aChildElement;
        if (aNext == null && aOrder.indexOf (_getXsdName (aChildElement)) > nIndex)
          aNext = aChildElement;
      }
    final Element aTarget;
    final String sPosition;
    // The namespaces in scope at the declaration, which is inserted before the target
    final Element aScope;
    if (aNext != null)
    {
      aTarget = aNext;
      sPosition = InsertMutator.POS_BEFORE;
      aScope = aParent;
    }
    else
      if (aLast != null)
      {
        aTarget = aLast;
        sPosition = InsertMutator.POS_AFTER;
        aScope = aParent;
      }
      else
      {
        aTarget = aParent;
        sPosition = InsertMutator.POS_LAST_CHILD;
        aScope = aParent.getParentNode () instanceof final Element aGrandParent ? aGrandParent : null;
      }
    final XmlPermXsdInstanceBuilder aBuilder = new XmlPermXsdInstanceBuilder (m_aSchema, aScope);
    final String sFragment = aBuilder.buildElement (aDecl, aForced, aAttribute);
    if (sFragment == null)
      return aBuilder.getError ();
    final int nBefore = aCandidates.size ();
    _addCandidate (aCandidates,
                   nAssertIndex,
                   new Claim (sID, true),
                   aTarget,
                   InsertMutator.NAME,
                   new CommonsArrayList <> (new Param (InsertMutator.PARAM_XML, sFragment), new Param (InsertMutator.PARAM_POSITION, sPosition)));
    return aCandidates.size () > nBefore ? null : "The fragment cannot be written into a declaration";
  }

  /**
   * Derive the candidates of a test (or of a part of a compound test) with a recognised form at the
   * first context node.
   *
   * @return <code>null</code> if candidates were added, else the reason why not.
   */
  @Nullable
  private String _addShapeCandidates (@NonNull final ICommonsList <Candidate> aCandidates,
                                      final int nAssertIndex,
                                      @NonNull final String sID,
                                      @NonNull final SchematronTestShape aShape,
                                      @NonNull final Node aContext,
                                      @NonNull final IXPathDocumentEvaluator aEvaluator,
                                      @NonNull final ProcessingInstruction aDummyPi,
                                      @NonNull final Map <String, String> aNamespaces,
                                      @Nullable final Map <List <Integer>, IXsdTypeDefinitionView> aTypes)
  {
    if (_isLimitTooLarge (aShape))
      return "The limit " + aShape.number () + " of the " + aShape.kind () + " test is larger than " + _getMaxLimit (aShape.kind ());
    if (aShape.kind () == SchematronTestShape.EKind.ABSENT)
      return _addAbsenceCandidates (aCandidates, nAssertIndex, sID, aShape.path (), aContext, aEvaluator, aDummyPi, aNamespaces, aTypes);

    final ICommonsList <String> aPathErrors = new CommonsArrayList <> ();
    final List <Node> aNodes = ".".equals (aShape.path ()) ? List.of (aContext)
                                                           : aEvaluator.selectNodes (aShape.path (),
                                                                                     aContext,
                                                                                     aDummyPi,
                                                                                     aNamespaces,
                                                                                     aPathErrors::add);
    if (aNodes == null)
      return "The path '" + aShape.path () + "' cannot be evaluated: " + aPathErrors;
    final int nBefore = aCandidates.size ();
    _addCandidatesOfShape (aCandidates, nAssertIndex, sID, aShape, aContext, new CommonsArrayList <> (aNodes));
    return aCandidates.size () > nBefore ? null : "No mutation can be derived for the " + aShape.kind () + " test at the first context node";
  }

  /**
   * Derive the candidates of a compound test: the branches of a top-level <code>or</code> are
   * evaluated for the instance; if exactly one holds, the candidates of its parts (joined with
   * <code>and</code>) with a recognised form are derived - breaking such a part makes the whole test
   * false, keeping it true keeps the test true. The claims are confirmed like all others.
   *
   * @return <code>null</code> if candidates were added, else the reason why not.
   */
  @Nullable
  private String _addCompoundCandidates (@NonNull final ICommonsList <Candidate> aCandidates,
                                         final int nAssertIndex,
                                         @NonNull final String sID,
                                         @NonNull final String sTest,
                                         @NonNull final Node aContext,
                                         @NonNull final IXPathDocumentEvaluator aEvaluator,
                                         @NonNull final ProcessingInstruction aDummyPi,
                                         @NonNull final Map <String, String> aNamespaces,
                                         @Nullable final Map <List <Integer>, IXsdTypeDefinitionView> aTypes)
  {
    final ICommonsList <ICommonsList <String>> aBranches = SchematronTestShape.getBranches (sTest);
    if (aBranches.size () == 1 && aBranches.getFirstOrNull ().size () == 1)
      return "The form of the test is not supported";

    // The branch that holds for the instance
    ICommonsList <String> aActive = null;
    int nActive = 0;
    for (final ICommonsList <String> aBranch : aBranches)
    {
      final ICommonsList <String> aErrors = new CommonsArrayList <> ();
      final String sBranch = "(" + StringImplode.imploder ().source (aBranch).separator (") and (").build () + ")";
      final String sValue = aEvaluator.evaluateString ("boolean(" + sBranch + ")", aContext, aDummyPi, aNamespaces, aErrors::add);
      if (sValue == null)
        return "A branch of the test cannot be evaluated: " + aErrors.getFirstOrNull ();
      if ("true".equals (sValue))
      {
        nActive++;
        aActive = aBranch;
      }
    }
    if (nActive != 1)
      return nActive == 0 ? "No branch of the test holds for the instance" : "More than one branch of the test holds for the instance";

    final int nBefore = aCandidates.size ();
    for (final String sPart : aActive)
    {
      final SchematronTestShape aPartShape = SchematronTestShape.of (sPart);
      if (aPartShape != null)
        _addShapeCandidates (aCandidates, nAssertIndex, sID, aPartShape, aContext, aEvaluator, aDummyPi, aNamespaces, aTypes);
    }
    return aCandidates.size () > nBefore ? null : "No part of the branch that holds has a supported form";
  }

  /**
   * Analyse all assertions of the Schematrons against the base document and derive the candidates.
   */
  private void _collectCandidates (@NonNull final Document aBase,
                                   @NonNull final ICommonsSet <String> aFiredOnBase,
                                   @NonNull final ICommonsList <AssertState> aAsserts,
                                   @NonNull final ICommonsList <Candidate> aCandidates)
  {
    // The evaluator needs the declaration of the variable $pi in the document; Schematron expressions
    // do not use it, and it is removed again
    final Map <List <Integer>, IXsdTypeDefinitionView> aTypes = _getElementTypes (aBase);
    final ProcessingInstruction aDummyPi = aBase.createProcessingInstruction (CXmlPerm.PI_TARGET_XMLPERM, "");
    aBase.appendChild (aDummyPi);
    final IXPathDocumentEvaluator aEvaluator = new XmlPermXPath31Evaluator ().createForDocument (aBase);
    for (final PSSchema aRules : m_aRules)
    {
      final Map <String, String> aNamespaces = _getNamespaces (aRules);
      for (final PSPattern aPattern : aRules.getAllPatterns ())
      {
        // Only the first matching rule of a pattern fires for a node
        final ICommonsSet <Node> aHandled = new CommonsHashSet <> ();
        for (final PSRule aRule : aPattern.getAllRules ())
        {
          final String sContext = aRule.getContext ();
          final ICommonsList <String> aContextErrors = new CommonsArrayList <> ();
          final List <Node> aMatched = sContext == null ? null
                                                        : aEvaluator.selectNodes ("//(" + sContext + ")",
                                                                                  aBase,
                                                                                  aDummyPi,
                                                                                  aNamespaces,
                                                                                  aContextErrors::add);
          final ICommonsList <Node> aContextNodes = new CommonsArrayList <> ();
          if (aMatched != null)
            for (final Node aNode : aMatched)
              if (aHandled.add (aNode))
                aContextNodes.add (aNode);

          for (final PSAssertReport aAssert : aRule.getAllAssertReports ())
          {
            final AssertState aState = new AssertState (aAssert, sContext == null ? "" : sContext);
            final int nAssertIndex = aAsserts.size ();
            aAsserts.add (aState);
            final String sID = aAssert.getID ();
            final String sTest = aAssert.getTest () == null ? "" : aAssert.getTest ();
            if (sID == null)
              aState.m_eStatus = ESchematronCoverageStatus.NO_ID;
            else
              if (aFiredOnBase.contains (sID))
                aState.m_eStatus = ESchematronCoverageStatus.FIRES_ON_BASE;
              else
                if (aAssert.isReport ())
                {
                  aState.m_eStatus = ESchematronCoverageStatus.UNSUPPORTED;
                  aState.m_sDetail = "Reports are not supported";
                }
                else
                  if (aMatched == null)
                  {
                    aState.m_eStatus = ESchematronCoverageStatus.UNSUPPORTED;
                    aState.m_sDetail = "The context cannot be evaluated: " + aContextErrors;
                  }
                  else
                    if (aContextNodes.isEmpty ())
                      aState.m_eStatus = ESchematronCoverageStatus.NOT_REACHABLE;
                    else
                    {
                      final Node aContext = aContextNodes.getFirstOrNull ();
                      final SchematronTestShape aShape = sTest.indexOf ('$') >= 0 ? null : SchematronTestShape.of (sTest);
                      String sReason;
                      if (sTest.indexOf ('$') >= 0)
                        sReason = "The test uses variables";
                      else
                        if (aShape != null)
                          sReason = _addShapeCandidates (aCandidates,
                                                         nAssertIndex,
                                                         sID,
                                                         aShape,
                                                         aContext,
                                                         aEvaluator,
                                                         aDummyPi,
                                                         aNamespaces,
                                                         aTypes);
                        else
                        {
                          // Arithmetic rules: an equation p = expression
                          final ICommonsList <SchematronEquation> aEquations = SchematronEquation.getAll (sTest);
                          sReason = aEquations.isEmpty () ? null
                                                          : _addEquationCandidates (aCandidates,
                                                                                    nAssertIndex,
                                                                                    sID,
                                                                                    aEquations,
                                                                                    aContext,
                                                                                    aBase,
                                                                                    aEvaluator,
                                                                                    aDummyPi,
                                                                                    aNamespaces);
                          if (aEquations.isEmpty () || sReason != null)
                          {
                            // Compound tests: the parts of the branch that holds
                            final String sCompoundReason = _addCompoundCandidates (aCandidates,
                                                                                   nAssertIndex,
                                                                                   sID,
                                                                                   sTest,
                                                                                   aContext,
                                                                                   aEvaluator,
                                                                                   aDummyPi,
                                                                                   aNamespaces,
                                                                                   aTypes);
                            if (sCompoundReason == null)
                            {
                              sReason = null;
                              aState.m_bFromCompound = true;
                            }
                            else
                              if (aEquations.isEmpty ())
                                sReason = sCompoundReason;
                          }
                        }
                      if (sReason != null)
                      {
                        aState.m_eStatus = ESchematronCoverageStatus.UNSUPPORTED;
                        aState.m_sDetail = sReason;
                      }
                    }
          }
        }
      }
    }
    aBase.removeChild (aDummyPi);
  }

  /**
   * Create and validate all documents of a document with declarations.
   *
   * @return Per declaration ID the outcomes of its variants, in variant order; <code>null</code> if
   *         the document has errors.
   */
  @Nullable
  private ICommonsOrderedMap <String, ICommonsList <Outcome>> _runDocument (@NonNull final XmlPermEngine aEngine,
                                                                          final byte @NonNull [] aXml,
                                                                          @Nullable final String sResourceID,
                                                                          final boolean bCheckSchematron,
                                                                          @NonNull final ErrorList aErrors)
  {
    final XmlPermAnalysis aAnalysis = aEngine.analyze (aXml, sResourceID);
    if (aAnalysis.hasErrors ())
    {
      aErrors.addAll (aAnalysis.getErrorList ());
      return null;
    }
    final XmlPermXsdValidator aXsd = new XmlPermXsdValidator (m_aSchema);
    final ICommonsOrderedMap <String, ICommonsList <Outcome>> ret = new CommonsLinkedHashMap <> ();
    for (final MutationDeclaration aDecl : aAnalysis.getAllDeclarations ())
      if (aDecl.getID () != null && aDecl.getAllTargets ().size () == 1)
        ret.put (aDecl.getID (), new CommonsArrayList <> ());
    aEngine.generate (aAnalysis, aResult -> {
      final MutationResult.AppliedMutation aApplied = aResult.getAllAppliedMutations ().getFirstOrNull ();
      final ICommonsList <Outcome> aOutcomes = ret.get (aApplied.declaration ().getID ());
      if (aOutcomes == null)
        return;
      final byte [] aBytes = aResult.getAsBytes ();
      final boolean bValid = aXsd.check (aResult).verdict () != EXsdVerdict.INVALID;
      ICommonsSet <String> aFired = null;
      if (bCheckSchematron && bValid)
      {
        final SchematronCheckResult aCheck = m_aSchValidator.check (aBytes, Set.of (), Set.of ());
        if (aCheck.error () == null)
          aFired = aCheck.getFiredRuleIDs ();
      }
      aOutcomes.add (new Outcome (aApplied.variantName (), _getHash (aBytes), bValid, aFired));
    });
    return ret;
  }

  private static void _insertBefore (@NonNull final Element aElement, @NonNull final String sTarget, @NonNull final String sData)
  {
    final Document aDoc = aElement.getOwnerDocument ();
    final Node aParent = aElement.getParentNode ();
    final Text aWs = XmlPermDomHelper.getPrecedingWhitespace (aElement);
    aParent.insertBefore (aDoc.createProcessingInstruction (sTarget, sData), aElement);
    // Keep the indentation: the declaration on its own line
    if (aWs != null)
      aParent.insertBefore (aDoc.createTextNode (aWs.getData ()), aElement);
  }

  /**
   * @return The new declaration, placed after the given one on its own line.
   */
  @NonNull
  private static ProcessingInstruction _insertAfter (@NonNull final ProcessingInstruction aPi, @NonNull final String sData)
  {
    final Document aDoc = aPi.getOwnerDocument ();
    final Node aParent = aPi.getParentNode ();
    final Node aNext = aPi.getNextSibling ();
    final Text aWs = XmlPermDomHelper.getPrecedingWhitespace (aPi);
    if (aWs != null)
      aParent.insertBefore (aDoc.createTextNode (aWs.getData ()), aNext);
    final ProcessingInstruction ret = aDoc.createProcessingInstruction (aPi.getTarget (), sData);
    aParent.insertBefore (ret, aNext);
    return ret;
  }

  @NonNull
  private static String _getPiTarget (@NonNull final Node aNode)
  {
    // The target of existing declarations, so that they stay valid
    for (Node aChild = aNode.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
      if (XmlPermDomHelper.isDeclarationPi (aChild) && aChild instanceof final ProcessingInstruction aPi)
        return aPi.getTarget ();
      else
        if (aChild instanceof Element)
        {
          final String ret = _getPiTarget (aChild);
          if (!CXmlPerm.PI_TARGET_XMLPERM.equals (ret))
            return ret;
        }
    return CXmlPerm.PI_TARGET_XMLPERM;
  }

  @NonNull
  private static String _getClaimKey (@NonNull final ICommonsOrderedSet <Claim> aClaims)
  {
    final StringBuilder aSB = new StringBuilder ();
    for (final Claim aClaim : aClaims)
      aSB.append (aClaim.fire () ? '+' : '-').append (aClaim.id ()).append (' ');
    return aSB.toString ();
  }

  @NonNull
  private static String _getClaimData (@NonNull final ICommonsOrderedSet <Claim> aClaims)
  {
    final ICommonsList <String> aFire = new CommonsArrayList <> ();
    final ICommonsList <String> aNotFire = new CommonsArrayList <> ();
    for (final Claim aClaim : aClaims)
      (aClaim.fire () ? aFire : aNotFire).add (aClaim.id ());
    final StringBuilder aSB = new StringBuilder ();
    if (aFire.isNotEmpty ())
      _appendKey (aSB, CXmlPerm.KEY_SCHEMATRON_INVALID, StringImplode.getImploded (' ', aFire));
    if (aNotFire.isNotEmpty ())
      _appendKey (aSB, CXmlPerm.KEY_SCHEMATRON_VALID, StringImplode.getImploded (' ', aNotFire));
    return aSB.toString ();
  }

  @NonNull
  private static String _getVariantsData (@NonNull final ICommonsList <String> aNames)
  {
    final StringBuilder aSB = new StringBuilder ();
    for (final String sName : aNames)
      _appendKey (aSB, CXmlPerm.KEY_VARIANTS, sName);
    return aSB.toString ();
  }

  /**
   * Group variant names by their claims, in variant order.
   *
   * @return Claim key to the names; the claims of a key are in <code>aClaimsOfKey</code>.
   */
  @NonNull
  private static ICommonsOrderedMap <String, ICommonsList <String>> _group (@NonNull final ICommonsList <String> aNames,
                                                                          @NonNull final Map <String, ICommonsOrderedSet <Claim>> aClaimsOfName,
                                                                          @NonNull final Map <String, ICommonsOrderedSet <Claim>> aClaimsOfKey)
  {
    final ICommonsOrderedMap <String, ICommonsList <String>> ret = new CommonsLinkedHashMap <> ();
    for (final String sName : aNames)
    {
      final ICommonsOrderedSet <Claim> aClaims = aClaimsOfName.getOrDefault (sName, new CommonsLinkedHashSet <> ());
      final String sKey = _getClaimKey (aClaims);
      aClaimsOfKey.put (sKey, aClaims);
      ret.computeIfAbsent (sKey, k -> new CommonsArrayList <> ()).add (sName);
    }
    return ret;
  }

  @Nullable
  private static ProcessingInstruction _findDeclarationRecursive (@NonNull final Node aNode, @NonNull final String sID)
  {
    for (Node aChild = aNode.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
      if (XmlPermDomHelper.isDeclarationPi (aChild) && aChild instanceof final ProcessingInstruction aPi)
      {
        final MutationParameters aParams = DeclarationParser.parse (aPi.getData (), x -> {});
        if (aParams != null && sID.equals (aParams.getFirst (CXmlPerm.KEY_ID)))
          return aPi;
      }
      else
        if (aChild instanceof Element)
        {
          final ProcessingInstruction ret = _findDeclarationRecursive (aChild, sID);
          if (ret != null)
            return ret;
        }
    return null;
  }

  /**
   * Set <code>xpath-version="3.1"</code> in the document declaration: in the existing one, else in a
   * new one before the root element.
   */
  private static void _setXPath31 (@NonNull final Document aDoc, @NonNull final String sPiTarget)
  {
    final String sKey = CXmlPerm.KEY_XPATH_VERSION + "=\"3.1\"";
    final Element aRoot = aDoc.getDocumentElement ();
    for (Node aNode = aDoc.getFirstChild (); aNode != null && aNode != aRoot; aNode = aNode.getNextSibling ())
      if (XmlPermDomHelper.isDeclarationPi (aNode) && aNode instanceof final ProcessingInstruction aPi)
      {
        final MutationParameters aParams = DeclarationParser.parse (aPi.getData (), x -> {});
        if (aParams != null && aParams.getAllKeys ().containsAny (CXmlPerm::isDocumentKey))
        {
          aPi.setData (XPATH_VERSION_KEY.matcher (aPi.getData ()).replaceAll ("").trim () + " " + sKey);
          return;
        }
      }
    aDoc.insertBefore (aDoc.createProcessingInstruction (sPiTarget, sKey), aRoot);
  }

  /**
   * Write the claims of a declaration of the XML Schema coverage: appended if all its variants have
   * the same claims, else the declaration is split with <code>variants</code>.
   */
  private static void _writeXsdDeclaration (@NonNull final ProcessingInstruction aPi,
                                            @NonNull final String sID,
                                            @NonNull final ICommonsList <String> aNames,
                                            @NonNull final Map <String, ICommonsOrderedSet <Claim>> aClaimsOfName)
  {
    final ICommonsOrderedMap <String, ICommonsOrderedSet <Claim>> aClaimsOfKey = new CommonsLinkedHashMap <> ();
    final ICommonsOrderedMap <String, ICommonsList <String>> aGroups = _group (aNames, aClaimsOfName, aClaimsOfKey);
    final String sWithoutID = ID_KEY.matcher (aPi.getData ()).replaceAll ("").trim ();
    if (aGroups.size () == 1)
    {
      aPi.setData (sWithoutID + _getClaimData (aClaimsOfKey.getFirstValue ()) + " " + CXmlPerm.KEY_ID + "=\"" + sID + "\"");
      return;
    }
    if (aNames.containsAny (x -> !_isWritable (x)))
      return;
    ProcessingInstruction aLast = null;
    char cSuffix = 'a';
    for (final Map.Entry <String, ICommonsList <String>> aEntry : aGroups.entrySet ())
    {
      final String sData = sWithoutID +
                           _getVariantsData (aEntry.getValue ()) +
                           _getClaimData (aClaimsOfKey.get (aEntry.getKey ())) +
                           " " +
                           CXmlPerm.KEY_ID +
                           "=\"" +
                           sID +
                           cSuffix +
                           "\"";
      if (aLast == null)
      {
        aPi.setData (sData);
        aLast = aPi;
      }
      else
        aLast = _insertAfter (aLast, sData);
      cSuffix++;
    }
  }

  /**
   * Create the declarations that cover the XML Schema and the Schematron rules for an instance.
   *
   * @param aXml
   *        The instance. It should be valid against the schema and the Schematron. May not be
   *        <code>null</code>.
   * @param sResourceID
   *        An ID of the instance for error locations. May be <code>null</code>.
   * @return The result. Never <code>null</code>.
   */
  @NonNull
  public XmlPermSchematronCoverageResult generate (final byte @NonNull [] aXml, @Nullable final String sResourceID)
  {
    ValueEnforcer.notNull (aXml, "Xml");
    final ErrorList aErrors = new ErrorList ();
    final ICommonsList <AssertState> aAsserts = new CommonsArrayList <> ();

    // The XML Schema coverage first
    final XmlPermCoverageResult aXsdResult = m_aXsdGenerator.generate (aXml, sResourceID);
    aErrors.addAll (aXsdResult.errors ());
    final Document aCovered = aXsdResult.document ();
    if (aCovered == null)
      return new XmlPermSchematronCoverageResult (null, new CommonsArrayList <> (), aErrors);

    final XmlPermEngine aEngine = new XmlPermEngine (new XmlPermSettings ().setSchemaTypeSource (new XmlPermXsdTypeSource (m_aSchema))
                                                                           .setXPath31Evaluator (new XmlPermXPath31Evaluator ()));
    final XmlPermAnalysis aCoveredAnalysis = aEngine.analyze (XmlPermSerializer.getAsBytes (aCovered), sResourceID);
    if (aCoveredAnalysis.hasErrors ())
    {
      aErrors.addAll (aCoveredAnalysis.getErrorList ());
      return new XmlPermSchematronCoverageResult (null, new CommonsArrayList <> (), aErrors);
    }
    // The document without declarations
    final Document aBase = aCoveredAnalysis.getDocument ();
    final SchematronCheckResult aBaseCheck = m_aSchValidator.check (XmlPermSerializer.getAsBytes (aBase), Set.of (), Set.of ());
    if (aBaseCheck.error () != null)
    {
      aErrors.add (SingleError.builderError ()
                              .errorLocation (new SimpleLocation (sResourceID))
                              .errorText (aBaseCheck.error ())
                              .build ());
      return new XmlPermSchematronCoverageResult (null, new CommonsArrayList <> (), aErrors);
    }
    if (aBaseCheck.fired ().isNotEmpty ())
      aErrors.add (SingleError.builderWarn ()
                              .errorLocation (new SimpleLocation (sResourceID))
                              .errorText ("The input fires the Schematron rule(s) " +
                                          aBaseCheck.getFiredRuleIDs () +
                                          " - they cannot be covered")
                              .build ());

    // Derive the candidates from the rules
    final ICommonsList <Candidate> aCandidates = new CommonsArrayList <> ();
    _collectCandidates (aBase, aBaseCheck.getFiredRuleIDs (), aAsserts, aCandidates);
    _warnAboutRules (aAsserts, sResourceID, aErrors);

    // All documents of the XML Schema coverage, before the base document is changed
    final ICommonsOrderedMap <String, ICommonsList <Outcome>> aXsdOutcomes = _runDocument (aEngine,
                                                                                         XmlPermSerializer.getAsBytes (aCovered),
                                                                                         sResourceID,
                                                                                         false,
                                                                                         aErrors);
    // All documents of the candidates, in one document
    for (final Candidate aCandidate : aCandidates)
      _insertBefore (aCandidate.anchor (),
                     CXmlPerm.PI_TARGET_XMLPERM,
                     aCandidate.data () + " " + CXmlPerm.KEY_ID + "=\"" + TEMP_ID_PREFIX + aCandidate.index () + "\"");
    // Recomputed values are XPath 3.1 expressions
    final boolean bRecompute = aCandidates.containsAny (x -> x.data ().contains (CXmlPerm.KEY_RECOMPUTE_XPATH + "="));
    if (bRecompute)
      aBase.insertBefore (aBase.createProcessingInstruction (CXmlPerm.PI_TARGET_XMLPERM, CXmlPerm.KEY_XPATH_VERSION + "=\"3.1\""),
                          aBase.getDocumentElement ());
    final ICommonsOrderedMap <String, ICommonsList <Outcome>> aCandidateOutcomes = aCandidates.isEmpty () ? new CommonsLinkedHashMap <> ()
                                                                                                         : _runDocument (aEngine,
                                                                                                                         XmlPermSerializer.getAsBytes (aBase),
                                                                                                                         sResourceID,
                                                                                                                         true,
                                                                                                                         aErrors);
    if (aXsdOutcomes == null || aCandidateOutcomes == null)
      return new XmlPermSchematronCoverageResult (null, new CommonsArrayList <> (), aErrors);

    // The owner of a document is the first declaration variant that creates it
    final ICommonsMap <String, String> aOwnerOfHash = new CommonsHashMap <> ();
    for (final Map.Entry <String, ICommonsList <Outcome>> aEntry : aXsdOutcomes.entrySet ())
      for (final Outcome aOutcome : aEntry.getValue ())
        aOwnerOfHash.putIfAbsent (aOutcome.hash (), aEntry.getKey () + "\n" + aOutcome.variantName ());
    final ICommonsMap <String, ICommonsMap <String, ICommonsOrderedSet <Claim>>> aClaimsOfDecl = new CommonsHashMap <> ();
    for (final Candidate aCandidate : aCandidates)
    {
      final AssertState aState = aAsserts.get (aCandidate.assertIndex ());
      final String sCandidateID = TEMP_ID_PREFIX + aCandidate.index ();
      final ICommonsList <Outcome> aOutcomes = aCandidateOutcomes.get (sCandidateID);
      if (aOutcomes == null)
        continue;
      for (final Outcome aOutcome : aOutcomes)
      {
        if (!aOutcome.valid () || aOutcome.fired () == null)
          continue;
        aState.m_bAnyValid = true;
        if (aOutcome.fired ().contains (aCandidate.claim ().id ()) != aCandidate.claim ().fire ())
          continue;
        aState.m_nDocuments++;
        final String sOwner = aOwnerOfHash.computeIfAbsent (aOutcome.hash (), k -> sCandidateID + "\n" + aOutcome.variantName ());
        final int nSep = sOwner.indexOf ('\n');
        aClaimsOfDecl.computeIfAbsent (sOwner.substring (0, nSep), k -> new CommonsHashMap <> ())
                     .computeIfAbsent (sOwner.substring (nSep + 1), k -> new CommonsLinkedHashSet <> ())
                     .add (aCandidate.claim ());
      }
    }

    // Claims of the XML Schema coverage declarations
    for (final Map.Entry <String, ICommonsList <Outcome>> aEntry : aXsdOutcomes.entrySet ())
    {
      final ICommonsMap <String, ICommonsOrderedSet <Claim>> aClaims = aClaimsOfDecl.get (aEntry.getKey ());
      if (aClaims == null || !aEntry.getKey ().startsWith (XSD_COVERAGE_ID_PREFIX))
        continue;
      final ProcessingInstruction aPi = _findDeclarationRecursive (aCovered, aEntry.getKey ());
      if (aPi != null)
        _writeXsdDeclaration (aPi, aEntry.getKey (), aEntry.getValue ().getAllMapped (Outcome::variantName), aClaims);
    }

    // New declarations for the candidates with own documents
    int nIndex = 0;
    boolean bRecomputeWritten = false;
    final String sPiTarget = _getPiTarget (aCovered);
    for (final Candidate aCandidate : aCandidates)
    {
      final String sCandidateID = TEMP_ID_PREFIX + aCandidate.index ();
      final ICommonsMap <String, ICommonsOrderedSet <Claim>> aClaims = aClaimsOfDecl.get (sCandidateID);
      if (aClaims == null)
        continue;
      final ICommonsList <String> aAllNames = aCandidateOutcomes.get (sCandidateID).getAllMapped (Outcome::variantName);
      final ICommonsList <String> aOwnNames = aAllNames.getAll (aClaims::containsKey);
      final Element aAnchor = _getElementByPath (aCovered, XmlPermDomHelper.getElementPath (aCandidate.anchor ()));
      if (aAnchor == null)
        continue;
      final ICommonsOrderedMap <String, ICommonsOrderedSet <Claim>> aClaimsOfKey = new CommonsLinkedHashMap <> ();
      for (final Map.Entry <String, ICommonsList <String>> aGroup : _group (aOwnNames, aClaims, aClaimsOfKey).entrySet ())
      {
        nIndex++;
        final ICommonsOrderedSet <Claim> aGroupClaims = aClaimsOfKey.get (aGroup.getKey ());
        final ICommonsList <String> aIDs = new CommonsArrayList <> (aGroupClaims, Claim::id);
        final AssertState aState = aAsserts.get (aCandidate.assertIndex ());
        final String sMessage = _getMessage (aState.m_aAssert);
        // Messages often start with their ID already, like "[BR-01]-..."
        final String sDescription = aIDs.size () == 1 ? sMessage.startsWith ("[" + aIDs.getFirstOrNull () + "]") ? sMessage
                                                                                                                : aIDs.getFirstOrNull () +
                                                                                                                  ": " +
                                                                                                                  sMessage
                                                      : StringImplode.getImploded (", ", aIDs);
        final StringBuilder aSB = new StringBuilder (aCandidate.data ());
        if (aGroup.getValue ().size () != aAllNames.size ())
        {
          // The variant names are only written if the declaration is split
          if (aGroup.getValue ().containsAny (x -> !_isWritable (x)))
          {
            aErrors.add (SingleError.builderWarn ()
                                    .errorLocation (new SimpleLocation (sResourceID))
                                    .errorText ("The claims " +
                                                aIDs +
                                                " cannot be written: a variant name contains both kinds of quotes or '?>'")
                                    .build ());
            continue;
          }
          aSB.append (_getVariantsData (aGroup.getValue ()));
        }
        aSB.append (_getClaimData (aGroupClaims));
        if (_isWritable (sDescription))
          _appendKey (aSB, CXmlPerm.KEY_DESCRIPTION, sDescription);
        _appendKey (aSB, CXmlPerm.KEY_ID, ID_PREFIX + nIndex);
        _insertBefore (aAnchor, sPiTarget, aSB.toString ());
        if (aCandidate.data ().contains (CXmlPerm.KEY_RECOMPUTE_XPATH + "="))
          bRecomputeWritten = true;
      }
    }

    if (bRecomputeWritten)
      _setXPath31 (aCovered, sPiTarget);

    // The status of the assertions with candidates
    final ICommonsList <SchematronAssertCoverage> aResult = new CommonsArrayList <> ();
    final ICommonsSet <Integer> aWithCandidates = new CommonsHashSet <> ();
    for (final Candidate aCandidate : aCandidates)
      aWithCandidates.add (Integer.valueOf (aCandidate.assertIndex ()));
    for (int i = 0; i < aAsserts.size (); ++i)
    {
      final AssertState aState = aAsserts.get (i);
      if (aWithCandidates.contains (Integer.valueOf (i)))
      {
        aState.m_eStatus = aState.m_nDocuments > 0 ? ESchematronCoverageStatus.COVERED
                                                   : aState.m_bAnyValid ? ESchematronCoverageStatus.NOT_CONFIRMED
                                                                        : ESchematronCoverageStatus.SCHEMA_INVALID;
        // A part of a compound test is a guess: the change can make another branch hold - that is a limit of
        // the analysis, not a sign of a wrong rule
        if (aState.m_eStatus == ESchematronCoverageStatus.NOT_CONFIRMED && aState.m_bFromCompound)
        {
          aState.m_eStatus = ESchematronCoverageStatus.UNSUPPORTED;
          aState.m_sDetail = "No change of a part of the branch that holds makes the test false - another branch holds then";
        }
      }
      aResult.add (new SchematronAssertCoverage (aState.m_aAssert.getID (),
                                                 aState.m_sContext,
                                                 aState.m_aAssert.getTest () == null ? "" : aState.m_aAssert.getTest (),
                                                 aState.m_aAssert.isReport (),
                                                 aState.m_eStatus,
                                                 aState.m_nDocuments,
                                                 aState.m_sDetail));
    }
    return new XmlPermSchematronCoverageResult (aCovered, aResult, aErrors);
  }
}
