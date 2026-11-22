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
package com.helger.xmlperm.coverage;

import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

import javax.xml.XMLConstants;
import javax.xml.namespace.QName;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.ProcessingInstruction;
import org.w3c.dom.Text;

import com.helger.annotation.concurrent.ThreadSafe;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.location.SimpleLocation;
import com.helger.base.string.StringImplode;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashSet;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsSet;
import com.helger.diagnostics.error.SingleError;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.phoxtrot.xsd.XsdSchema;
import com.helger.xml.sax.InputSourceFactory;
import com.helger.xmlperm.api.ISchemaTypeLookup;
import com.helger.xmlperm.api.MutationParameters;
import com.helger.xmlperm.api.SchemaAttributeInfo;
import com.helger.xmlperm.api.SchemaElementInfo;
import com.helger.xmlperm.api.SchemaTypeInfo;
import com.helger.xmlperm.core.CXmlPerm;
import com.helger.xmlperm.core.DeclarationParser;
import com.helger.xmlperm.core.XmlPermDomHelper;
import com.helger.xmlperm.core.XmlPermDomReader;
import com.helger.xmlperm.core.XmlPermSerializer;
import com.helger.xmlperm.core.mutator.BooleanMutator;
import com.helger.xmlperm.core.mutator.DateTimeMutator;
import com.helger.xmlperm.core.mutator.EnumerationMutator;
import com.helger.xmlperm.core.mutator.FixedDefaultMutator;
import com.helger.xmlperm.core.mutator.IdRefMutator;
import com.helger.xmlperm.core.mutator.LengthMutator;
import com.helger.xmlperm.core.mutator.NilMutator;
import com.helger.xmlperm.core.mutator.NumberMutator;
import com.helger.xmlperm.core.mutator.OccurrenceMutator;
import com.helger.xmlperm.core.mutator.RemoveMutator;
import com.helger.xmlperm.core.mutator.ValuesMutator;
import com.helger.xmlperm.core.mutator.XsiTypeMutator;
import com.helger.xmlperm.xsd.PatternMutator;
import com.helger.xmlperm.xsd.XmlPermXsdTypeSource;

/**
 * Creates the mutation declarations that cover the checks of an XML Schema for an instance: the
 * instance is assessed with the schema (phoxtrot), and before every element the declarations are
 * inserted that test what the schema says about it - occurrence, nillable, fixed and default
 * values, <code>xsi:type</code> candidates of the type hierarchy, the value space of its simple content and of its attributes (numbers, dates and times,
 * booleans, enumerations, patterns, lengths, IDs) and required attributes. The generated document
 * can be passed to the engine directly; the mutators derive which variants are invalid, and the
 * removal of a required attribute is declared as <code>schema-invalid</code>. What the schema says is
 * written into the declarations as parameters (e.g. <code>min</code>/<code>max</code> of
 * <code>occurrence</code>, the bounds of <code>number</code>), so the document can also be run without
 * the schema; declarations that still need it say so in their <code>description</code>. The schema
 * files are named in the <code>generated-from</code> key of the document declaration.
 *
 * @author Philip Helger
 */
@ThreadSafe
public final class XmlPermCoverageGenerator
{
  private static final ICommonsSet <String> NUMERIC_TYPES = new CommonsHashSet <> ("decimal",
                                                                                  "integer",
                                                                                  "nonPositiveInteger",
                                                                                  "negativeInteger",
                                                                                  "long",
                                                                                  "int",
                                                                                  "short",
                                                                                  "byte",
                                                                                  "nonNegativeInteger",
                                                                                  "unsignedLong",
                                                                                  "unsignedInt",
                                                                                  "unsignedShort",
                                                                                  "unsignedByte",
                                                                                  "positiveInteger",
                                                                                  "double",
                                                                                  "float");
  private static final ICommonsSet <String> DATE_TIME_TYPES = new CommonsHashSet <> ("date",
                                                                                    "dateTime",
                                                                                    "time",
                                                                                    "gYear",
                                                                                    "gYearMonth");
  private static final ICommonsSet <String> STRING_TYPES = new CommonsHashSet <> ("string",
                                                                                 "normalizedString",
                                                                                 "token",
                                                                                 "language",
                                                                                 "NMTOKEN",
                                                                                 "Name",
                                                                                 "NCName",
                                                                                 "ID",
                                                                                 "IDREF",
                                                                                 "ENTITY",
                                                                                 "anyURI");

  /**
   * A declaration to add.
   *
   * @param mutator
   *        The mutator name.
   * @param attribute
   *        The qualified attribute name, <code>null</code> for the element.
   * @param schemaInvalid
   *        <code>true</code> to declare the expectation <code>schema-invalid</code>.
   */
  private record Planned (@NonNull String mutator,
                          @Nullable String attribute,
                          boolean schemaInvalid,
                          @NonNull ICommonsList <Param> params,
                          @Nullable String description)
  {}

  /**
   * A key with a value of a declaration.
   *
   * @param key
   *        The key.
   * @param value
   *        The value. It can be written (see {@link XmlPermCoverageGenerator#_isWritable(String)}).
   */
  private record Param (@NonNull String key, @NonNull String value)
  {}

  /**
   * The parameters of a value mutator.
   *
   * @param params
   *        The parameters that state what the schema says.
   * @param complete
   *        <code>false</code> if the parameters cannot express everything the mutator takes from the
   *        schema, so that the schema is still needed.
   */
  private record ValueParams (@NonNull ICommonsList <Param> params, boolean complete)
  {}

  private static final String NEEDS_SCHEMA = "; needs the schema";
  private static final Pattern GENERATED_FROM = Pattern.compile ("\\s*" +
                                                                 Pattern.quote (CXmlPerm.KEY_GENERATED_FROM) +
                                                                 "\\s*=\\s*(\"[^\"]*\"|'[^']*')",
                                                                 Pattern.CASE_INSENSITIVE);

  private final XmlPermXsdTypeSource m_aTypeSource;
  private final ICommonsList <String> m_aSchemaNames;

  /**
   * Constructor
   *
   * @param aSchema
   *        The compiled schema. It should be compiled with the documentation kept, so that the
   *        pattern facets can be covered. May not be <code>null</code>.
   */
  public XmlPermCoverageGenerator (@NonNull final XsdSchema aSchema)
  {
    this (aSchema, new CommonsArrayList <> ());
  }

  /**
   * Constructor
   *
   * @param aSchema
   *        The compiled schema. It should be compiled with the documentation kept, so that the
   *        pattern facets can be covered. May not be <code>null</code>.
   * @param aSchemaNames
   *        The names of the schema files (e.g. the file names without folder), written into the
   *        <code>generated-from</code> key of the document declaration. Empty for none. May not be
   *        <code>null</code>.
   */
  public XmlPermCoverageGenerator (@NonNull final XsdSchema aSchema, @NonNull final List <String> aSchemaNames)
  {
    ValueEnforcer.notNull (aSchema, "Schema");
    ValueEnforcer.notNullNoNullValue (aSchemaNames, "SchemaNames");
    m_aTypeSource = new XmlPermXsdTypeSource (aSchema);
    m_aSchemaNames = new CommonsArrayList <> (aSchemaNames);
  }

  /**
   * @return <code>true</code> if the value can be written as a quoted value of a declaration: it may
   *         not contain both quote characters, and not the end of a processing instruction.
   */
  private static boolean _isWritable (@NonNull final String sValue)
  {
    return !(sValue.indexOf ('"') >= 0 && sValue.indexOf ('\'') >= 0) && !sValue.contains ("?>");
  }

  private static void _appendKey (@NonNull final StringBuilder aSB, @NonNull final String sKey, @NonNull final String sValue)
  {
    final char cQuote = sValue.indexOf ('"') >= 0 ? '\'' : '"';
    aSB.append (' ').append (sKey).append ('=').append (cQuote).append (sValue).append (cQuote);
  }

  private static void _addParam (@NonNull final ICommonsList <Param> aParams,
                                 @NonNull final String sKey,
                                 @Nullable final Object aValue)
  {
    if (aValue != null)
      aParams.add (new Param (sKey, aValue.toString ()));
  }

  /**
   * @return The local name of a type display name like <code>{urn:x}Amount</code>.
   */
  @NonNull
  private static String _getLocalTypeName (@NonNull final String sTypeName)
  {
    final int nIndex = sTypeName.lastIndexOf ('}');
    return nIndex >= 0 ? sTypeName.substring (nIndex + 1) : sTypeName;
  }

  @NonNull
  private static String _getTypeDescription (@Nullable final String sAttribute, @NonNull final SchemaTypeInfo aType)
  {
    return (sAttribute == null ? "" : "Attribute " + sAttribute + ": ") +
           "schema type " +
           _getLocalTypeName (aType.typeName ()) +
           " (xs:" +
           aType.builtinType () +
           ")";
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
   * @return The mutators that test the value space of a simple type, in a fixed order.
   */
  @NonNull
  private static ICommonsList <String> _getValueMutators (@NonNull final SchemaTypeInfo aType)
  {
    final ICommonsList <String> ret = new CommonsArrayList <> ();
    if (!aType.isAtomic ())
      return ret;
    final String sBuiltin = aType.builtinType ();
    if (NUMERIC_TYPES.contains (sBuiltin))
      ret.add (NumberMutator.NAME);
    else
      if (DATE_TIME_TYPES.contains (sBuiltin))
        ret.add (DateTimeMutator.NAME);
      else
        if ("boolean".equals (sBuiltin))
          ret.add (BooleanMutator.NAME);
        else
          if ("ID".equals (sBuiltin) || "IDREF".equals (sBuiltin))
            ret.add (IdRefMutator.NAME);
    if (aType.enumeration ().isNotEmpty ())
      ret.add (EnumerationMutator.NAME);
    if (aType.patterns ().isNotEmpty ())
      ret.add (PatternMutator.NAME);
    if (STRING_TYPES.contains (sBuiltin) &&
        (aType.length () != null || aType.minLength () != null || aType.maxLength () != null))
      ret.add (LengthMutator.NAME);
    return ret;
  }

  /**
   * @return The parameters of a value mutator that state what the mutator takes from the schema type.
   */
  @NonNull
  private static ValueParams _getValueParams (@NonNull final String sMutator, @NonNull final SchemaTypeInfo aType)
  {
    final ICommonsList <Param> ret = new CommonsArrayList <> ();
    final String sBuiltin = aType.builtinType ();
    switch (sMutator)
    {
      case NumberMutator.NAME:
      {
        final boolean bDouble = "double".equals (sBuiltin) || "float".equals (sBuiltin);
        _addParam (ret,
                   NumberMutator.PARAM_TYPE,
                   bDouble ? NumberMutator.TYPE_DOUBLE
                           : "decimal".equals (sBuiltin) ? NumberMutator.TYPE_DECIMAL : NumberMutator.TYPE_INTEGER);
        _addParam (ret, NumberMutator.PARAM_MIN_INCLUSIVE, aType.minInclusive ());
        _addParam (ret, NumberMutator.PARAM_MIN_EXCLUSIVE, aType.minExclusive ());
        _addParam (ret, NumberMutator.PARAM_MAX_INCLUSIVE, aType.maxInclusive ());
        _addParam (ret, NumberMutator.PARAM_MAX_EXCLUSIVE, aType.maxExclusive ());
        if (!bDouble)
        {
          _addParam (ret, NumberMutator.PARAM_TOTAL_DIGITS, aType.totalDigits ());
          _addParam (ret, NumberMutator.PARAM_FRACTION_DIGITS, aType.fractionDigits ());
        }
        break;
      }
      case DateTimeMutator.NAME:
        _addParam (ret, DateTimeMutator.PARAM_TYPE, sBuiltin);
        _addParam (ret, DateTimeMutator.PARAM_MIN_INCLUSIVE, aType.minInclusive ());
        _addParam (ret, DateTimeMutator.PARAM_MIN_EXCLUSIVE, aType.minExclusive ());
        _addParam (ret, DateTimeMutator.PARAM_MAX_INCLUSIVE, aType.maxInclusive ());
        _addParam (ret, DateTimeMutator.PARAM_MAX_EXCLUSIVE, aType.maxExclusive ());
        _addParam (ret, DateTimeMutator.PARAM_EXPLICIT_TIMEZONE, aType.explicitTimezone ());
        break;
      case IdRefMutator.NAME:
        _addParam (ret, IdRefMutator.PARAM_KIND, "ID".equals (sBuiltin) ? IdRefMutator.KIND_ID : IdRefMutator.KIND_IDREF);
        break;
      case LengthMutator.NAME:
        if (aType.length () != null)
        {
          _addParam (ret, LengthMutator.PARAM_MIN_LENGTH, aType.length ());
          _addParam (ret, LengthMutator.PARAM_MAX_LENGTH, aType.length ());
        }
        else
        {
          _addParam (ret, LengthMutator.PARAM_MIN_LENGTH, aType.minLength ());
          _addParam (ret, LengthMutator.PARAM_MAX_LENGTH, aType.maxLength ());
        }
        break;
      case EnumerationMutator.NAME:
      {
        // Stated codes are taken as complete code list, which is only right for string based types;
        // the codes are trimmed and empty ones are dropped when read
        final ICommonsList <String> aCodes = aType.enumeration ();
        final String sSeparator = _getCodeSeparator (aCodes);
        if (!STRING_TYPES.contains (sBuiltin) ||
            sSeparator == null ||
            aCodes.containsAny (x -> x.isEmpty () || !x.equals (x.trim ())))
          return new ValueParams (ret, false);
        final String sCodes = StringImplode.imploder ().source (aCodes).separator (sSeparator + " ").build ();
        if (!_isWritable (sCodes))
          return new ValueParams (ret, false);
        _addParam (ret, EnumerationMutator.PARAM_CODES, sCodes);
        if (!ValuesMutator.DEFAULT_SEPARATOR.equals (sSeparator))
          _addParam (ret, EnumerationMutator.PARAM_SEPARATOR, sSeparator);
        break;
      }
      case PatternMutator.NAME:
      {
        // The key states the alternatives of one restriction step only
        if (aType.patterns ().size () != 1)
          return new ValueParams (ret, false);
        for (final String sPattern : aType.patterns ().getFirstOrNull ())
        {
          if (!_isWritable (sPattern))
            return new ValueParams (new CommonsArrayList <> (), false);
          _addParam (ret, PatternMutator.PARAM_PATTERN, sPattern);
        }
        break;
      }
      default:
        // boolean takes nothing from the schema that a parameter would have to state
        break;
    }
    for (final Param aParam : ret)
      if (!_isWritable (aParam.value ()))
        return new ValueParams (new CommonsArrayList <> (), false);
    return new ValueParams (ret, true);
  }

  @NonNull
  private static Planned _createValuePlanned (@NonNull final String sMutator,
                                              @Nullable final String sAttribute,
                                              @NonNull final SchemaTypeInfo aType)
  {
    final ValueParams aParams = _getValueParams (sMutator, aType);
    return new Planned (sMutator,
                        sAttribute,
                        false,
                        aParams.params (),
                        _getTypeDescription (sAttribute, aType) + (aParams.complete () ? "" : NEEDS_SCHEMA));
  }

  @NonNull
  private static ICommonsList <Param> _getFixedDefaultParams (@Nullable final String sFixed, @Nullable final String sDefault)
  {
    final ICommonsList <Param> ret = new CommonsArrayList <> ();
    if (sFixed != null && _isWritable (sFixed))
      _addParam (ret, FixedDefaultMutator.PARAM_FIXED, sFixed);
    else
      if (sFixed == null && sDefault != null && _isWritable (sDefault))
        _addParam (ret, FixedDefaultMutator.PARAM_DEFAULT, sDefault);
    return ret;
  }

  @NonNull
  private static String _getXsiTypeDescription (@NonNull final SchemaElementInfo aInfo)
  {
    return "xsi:type candidates of " +
           (aInfo.declaredType () == null ? "the anonymous type" : "type " + aInfo.declaredType ().getLocalPart ()) +
           ": " +
           aInfo.derivedTypes ().size () +
           " derived, " +
           aInfo.forbiddenTypes ().size () +
           " base or abstract" +
           NEEDS_SCHEMA;
  }

  /**
   * Name the schema files in the document declaration: in the existing one, else in a new one before
   * the root element.
   */
  private static void _setGeneratedFrom (@NonNull final Document aDoc,
                                         @NonNull final String sPiTarget,
                                         @NonNull final String sGeneratedFrom)
  {
    final StringBuilder aSB = new StringBuilder ();
    _appendKey (aSB, CXmlPerm.KEY_GENERATED_FROM, sGeneratedFrom);
    final String sKey = aSB.toString ();
    final Element aRoot = aDoc.getDocumentElement ();
    for (Node aNode = aDoc.getFirstChild (); aNode != null && aNode != aRoot; aNode = aNode.getNextSibling ())
      if (XmlPermDomHelper.isDeclarationPi (aNode) && aNode instanceof final ProcessingInstruction aPi)
      {
        final MutationParameters aParams = DeclarationParser.parse (aPi.getData (), x -> {});
        if (aParams != null && aParams.getAllKeys ().containsAny (CXmlPerm::isDocumentKey))
        {
          aPi.setData (GENERATED_FROM.matcher (aPi.getData ()).replaceAll ("").trim () + sKey);
          return;
        }
      }
    aDoc.insertBefore (aDoc.createProcessingInstruction (sPiTarget, sKey.trim ()), aRoot);
  }

  private static boolean _isFirstOfItsName (@NonNull final Element aElement)
  {
    for (Node aPrev = aElement.getPreviousSibling (); aPrev != null; aPrev = aPrev.getPreviousSibling ())
      if (aPrev instanceof final Element aPrevElement &&
          Objects.equals (aPrevElement.getNamespaceURI (), aElement.getNamespaceURI ()) &&
          Objects.equals (aPrevElement.getLocalName (), aElement.getLocalName ()))
        return false;
    return true;
  }

  /**
   * @return <code>true</code> if the attribute name can be resolved at a declaration directly before
   *         the element (the prefix must be bound outside of the element).
   */
  private static boolean _isAttributeNameResolvable (@NonNull final Element aElement, @NonNull final Attr aAttr)
  {
    final String sNamespaceUri = aAttr.getNamespaceURI ();
    if (sNamespaceUri == null || sNamespaceUri.isEmpty ())
      return true;
    final Node aParent = aElement.getParentNode ();
    return aParent instanceof final Element aParentElement &&
           sNamespaceUri.equals (aParentElement.lookupNamespaceURI (aAttr.getPrefix ()));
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

  private static void _collectElementsRecursive (@NonNull final Node aNode, @NonNull final ICommonsList <Element> aTarget)
  {
    for (Node aChild = aNode.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
      if (aChild instanceof final Element aElement)
      {
        aTarget.add (aElement);
        _collectElementsRecursive (aElement, aTarget);
      }
  }

  private static void _collectDeclarationPisRecursive (@NonNull final Node aNode, @NonNull final ICommonsList <Node> aTarget)
  {
    for (Node aChild = aNode.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
      if (XmlPermDomHelper.isDeclarationPi (aChild))
        aTarget.add (aChild);
      else
        if (aChild instanceof Element)
          _collectDeclarationPisRecursive (aChild, aTarget);
  }

  @NonNull
  private static String _getPiTarget (@NonNull final Document aDoc)
  {
    // The target of existing declarations, so that they stay valid
    final ICommonsList <Node> aPis = new CommonsArrayList <> ();
    _collectDeclarationPisRecursive (aDoc, aPis);
    for (final Node aPi : aPis)
      if (CXmlPerm.PI_TARGET_XMUTE.equals (aPi.getNodeName ()))
        return CXmlPerm.PI_TARGET_XMUTE;
    return CXmlPerm.PI_TARGET_XMLPERM;
  }

  /**
   * Create the covering declarations for an instance.
   *
   * @param aXml
   *        The instance. It should be valid against the schema. May not be <code>null</code>.
   * @param sResourceID
   *        An ID of the instance for error locations. May be <code>null</code>.
   * @return The result. Never <code>null</code>.
   */
  @NonNull
  public XmlPermCoverageResult generate (final byte @NonNull [] aXml, @Nullable final String sResourceID)
  {
    ValueEnforcer.notNull (aXml, "Xml");
    final ErrorList aErrors = new ErrorList ();
    final ICommonsList <CoverageDeclaration> aDecls = new CommonsArrayList <> ();
    final Document aDoc = XmlPermDomReader.read (InputSourceFactory.create (aXml), aErrors);
    if (aDoc == null)
      return new XmlPermCoverageResult (null, aDecls, aErrors);

    final ISchemaTypeLookup aLookup = m_aTypeSource.assess (XmlPermSerializer.getAsString (aDoc),
                                                            sText -> aErrors.add (SingleError.builderWarn ()
                                                                                             .errorLocation (new SimpleLocation (sResourceID))
                                                                                             .errorText (sText)
                                                                                             .build ()));
    final String sPiTarget = _getPiTarget (aDoc);

    // First collect, then insert, so that the element positions stay those of the assessment
    final ICommonsList <Element> aElements = new CommonsArrayList <> ();
    _collectElementsRecursive (aDoc, aElements);
    final ICommonsList <List <Integer>> aPaths = new CommonsArrayList <> ();
    for (final Element aElement : aElements)
      aPaths.add (XmlPermDomHelper.getElementPath (aElement));

    int nIndex = 0;
    for (int i = 0; i < aElements.size (); ++i)
    {
      final Element aElement = aElements.get (i);
      final List <Integer> aPath = aPaths.get (i);
      final SchemaElementInfo aElementInfo = aLookup.getElementInfo (aPath);
      final SchemaTypeInfo aType = aLookup.getTypeInfo (aPath, null);
      final String sElementName = aElement.getNodeName ();
      final ICommonsList <Planned> aToAdd = new CommonsArrayList <> ();

      if (aElementInfo != null)
      {
        if (aElementInfo.minOccurs () != null && _isFirstOfItsName (aElement))
        {
          final ICommonsList <Param> aParams = new CommonsArrayList <> ();
          _addParam (aParams, OccurrenceMutator.PARAM_MIN, aElementInfo.minOccurs ());
          if (aElementInfo.maxOccurs () != null)
            _addParam (aParams,
                       OccurrenceMutator.PARAM_MAX,
                       aElementInfo.maxOccurs ().intValue () == SchemaElementInfo.UNBOUNDED ? OccurrenceMutator.UNBOUNDED
                                                                                           : aElementInfo.maxOccurs ());
          aToAdd.add (new Planned (OccurrenceMutator.NAME, null, false, aParams, null));
        }
        if (aElementInfo.nillable ())
        {
          final ICommonsList <Param> aParams = new CommonsArrayList <> ();
          _addParam (aParams, NilMutator.PARAM_NILLABLE, "true");
          // A fixed value forbids xsi:nil="true" - that only the schema knows
          aToAdd.add (new Planned (NilMutator.NAME,
                                   null,
                                   false,
                                   aParams,
                                   aElementInfo.fixedValue () == null ? null : "Nillable with a fixed value" + NEEDS_SCHEMA));
        }
        if (aType != null && (aElementInfo.fixedValue () != null || aElementInfo.defaultValue () != null))
        {
          final ICommonsList <Param> aParams = _getFixedDefaultParams (aElementInfo.fixedValue (), aElementInfo.defaultValue ());
          aToAdd.add (new Planned (FixedDefaultMutator.NAME, null, false, aParams, aParams.isEmpty () ? "Value" + NEEDS_SCHEMA : null));
        }
        if (aElementInfo.derivedTypes ().isNotEmpty () || aElementInfo.forbiddenTypes ().isNotEmpty ())
          aToAdd.add (new Planned (XsiTypeMutator.NAME, null, false, new CommonsArrayList <> (), _getXsiTypeDescription (aElementInfo)));
      }
      if (aType != null && !XmlPermDomHelper.hasChildElements (aElement))
        for (final String sMutator : _getValueMutators (aType))
          aToAdd.add (_createValuePlanned (sMutator, null, aType));

      // Present attributes
      final NamedNodeMap aAttrs = aElement.getAttributes ();
      for (int j = 0; j < aAttrs.getLength (); ++j)
      {
        final Attr aAttr = (Attr) aAttrs.item (j);
        final String sAttrNs = aAttr.getNamespaceURI ();
        if (XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals (sAttrNs) || XMLConstants.W3C_XML_SCHEMA_INSTANCE_NS_URI.equals (sAttrNs))
          continue;
        final QName aName = new QName (sAttrNs == null ? XMLConstants.NULL_NS_URI : sAttrNs,
                                       aAttr.getLocalName () != null ? aAttr.getLocalName () : aAttr.getName ());
        final SchemaTypeInfo aAttrType = aLookup.getTypeInfo (aPath, aName);
        final SchemaAttributeInfo aUse = aElementInfo == null ? null : aElementInfo.getAttribute (aName);
        if (aAttrType == null && aUse == null)
          continue;
        if (!_isAttributeNameResolvable (aElement, aAttr))
        {
          aErrors.add (SingleError.builderWarn ()
                                  .errorLocation (new SimpleLocation (sResourceID))
                                  .errorText ("The attribute '" + aAttr.getName () + "' of element '" + sElementName +
                                              "' is not covered, because its prefix is declared on the element itself")
                                  .build ());
          continue;
        }
        if (aAttrType != null)
          for (final String sMutator : _getValueMutators (aAttrType))
            aToAdd.add (_createValuePlanned (sMutator, aAttr.getName (), aAttrType));
        if (aUse != null && (aUse.fixedValue () != null || aUse.defaultValue () != null))
        {
          final ICommonsList <Param> aParams = _getFixedDefaultParams (aUse.fixedValue (), aUse.defaultValue ());
          aToAdd.add (new Planned (FixedDefaultMutator.NAME,
                                   aAttr.getName (),
                                   false,
                                   aParams,
                                   aParams.isEmpty () ? "Value" + NEEDS_SCHEMA : null));
        }
        if (aUse != null && aUse.required ())
          aToAdd.add (new Planned (RemoveMutator.NAME, aAttr.getName (), true, new CommonsArrayList <> (), "Required attribute"));
      }

      // Absent attributes with a fixed or default value
      if (aElementInfo != null)
        for (final SchemaAttributeInfo aUse : aElementInfo.attributes ())
          if ((aUse.fixedValue () != null || aUse.defaultValue () != null) &&
              aUse.name ().getNamespaceURI ().isEmpty () &&
              !aElement.hasAttributeNS (null, aUse.name ().getLocalPart ()))
          {
            final ICommonsList <Param> aParams = _getFixedDefaultParams (aUse.fixedValue (), aUse.defaultValue ());
            aToAdd.add (new Planned (FixedDefaultMutator.NAME,
                                     aUse.name ().getLocalPart (),
                                     false,
                                     aParams,
                                     aParams.isEmpty () ? "Value" + NEEDS_SCHEMA : null));
          }

      for (final Planned aPlanned : aToAdd)
      {
        nIndex++;
        final StringBuilder aSB = new StringBuilder ();
        aSB.append (CXmlPerm.KEY_MUTATOR).append ("=\"").append (aPlanned.mutator ()).append ('"');
        if (aPlanned.attribute () != null)
          aSB.append (' ').append (CXmlPerm.KEY_ATTRIBUTE).append ("=\"").append (aPlanned.attribute ()).append ('"');
        for (final Param aParam : aPlanned.params ())
          _appendKey (aSB, aParam.key (), aParam.value ());
        if (aPlanned.schemaInvalid ())
          aSB.append (' ').append (CXmlPerm.KEY_SCHEMA_INVALID);
        if (aPlanned.description () != null && _isWritable (aPlanned.description ()))
          _appendKey (aSB, CXmlPerm.KEY_DESCRIPTION, aPlanned.description ());
        aSB.append (' ').append (CXmlPerm.KEY_ID).append ("=\"coverage-").append (nIndex).append ('"');
        final String sData = aSB.toString ();
        _insertBefore (aElement, sPiTarget, sData);
        aDecls.add (new CoverageDeclaration (sElementName, aPlanned.mutator (), aPlanned.attribute (), sData));
      }
    }

    // Name the schema in the document declaration
    final ICommonsList <String> aNames = m_aSchemaNames.getAll (XmlPermCoverageGenerator::_isWritable);
    if (aNames.isNotEmpty ())
      _setGeneratedFrom (aDoc, sPiTarget, StringImplode.imploder ().source (aNames).separator (", ").build ());
    return new XmlPermCoverageResult (aDoc, aDecls, aErrors);
  }
}
