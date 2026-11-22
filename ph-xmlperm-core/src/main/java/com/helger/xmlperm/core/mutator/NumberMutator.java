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
package com.helger.xmlperm.core.mutator;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.regex.Pattern;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.annotation.style.IsSPIImplementation;
import com.helger.base.string.XmlWhitespace;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsMap;
import com.helger.xmlperm.api.IMutationContext;
import com.helger.xmlperm.api.IMutationTarget;
import com.helger.xmlperm.api.MutatorParam;
import com.helger.xmlperm.api.SchemaTypeInfo;

/**
 * Mutator <code>number</code>: replaces numeric character content with values around the limits of
 * the number (<code>boundary</code>), with more digits than allowed (<code>precision</code>), with
 * other spellings of the same value (<code>lexical</code>), with values that are no number of the
 * type (<code>invalid</code>) and with values derived from the current value
 * (<code>relative</code>). The limits are named like the XML Schema facets. Without a parameter,
 * the type, limits and digits are taken from the schema type of the target, if the context has
 * one ({@link IMutationContext#getSchemaTypeInfo(IMutationTarget)}); a bound parameter replaces the
 * schema bounds of its side. Variants with the current content or with the value of an earlier
 * variant are skipped.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class NumberMutator extends AbstractCharacterDataMutator
{
  /** Mutator name */
  public static final String NAME = "number";

  private static final String PARAM_MODE = "mode";
  /** The key <code>type</code> */
  public static final String PARAM_TYPE = "type";
  /** The key <code>min-inclusive</code> */
  public static final String PARAM_MIN_INCLUSIVE = "min-inclusive";
  /** The key <code>max-inclusive</code> */
  public static final String PARAM_MAX_INCLUSIVE = "max-inclusive";
  /** The key <code>min-exclusive</code> */
  public static final String PARAM_MIN_EXCLUSIVE = "min-exclusive";
  /** The key <code>max-exclusive</code> */
  public static final String PARAM_MAX_EXCLUSIVE = "max-exclusive";
  /** The key <code>total-digits</code> */
  public static final String PARAM_TOTAL_DIGITS = "total-digits";
  /** The key <code>fraction-digits</code> */
  public static final String PARAM_FRACTION_DIGITS = "fraction-digits";

  private static final String MODE_BOUNDARY = "boundary";
  private static final String MODE_PRECISION = "precision";
  private static final String MODE_LEXICAL = "lexical";
  private static final String MODE_INVALID = "invalid";
  private static final String MODE_RELATIVE = "relative";
  private static final ICommonsList <String> ALL_MODES = new CommonsArrayList <> (MODE_BOUNDARY,
                                                                                 MODE_PRECISION,
                                                                                 MODE_LEXICAL,
                                                                                 MODE_INVALID,
                                                                                 MODE_RELATIVE);

  /** The value <code>decimal</code> */
  public static final String TYPE_DECIMAL = "decimal";
  /** The value <code>integer</code> */
  public static final String TYPE_INTEGER = "integer";
  /** The value <code>double</code> */
  public static final String TYPE_DOUBLE = "double";

  private static final int MAX_ABS_SCALE = 1100;

  private static final Pattern PATTERN_DECIMAL = Pattern.compile ("[+-]?([0-9]+(\\.[0-9]*)?|\\.[0-9]+)");
  private static final Pattern PATTERN_INTEGER = Pattern.compile ("[+-]?[0-9]+");
  private static final Pattern PATTERN_DOUBLE = Pattern.compile ("[+-]?([0-9]+(\\.[0-9]*)?|\\.[0-9]+)([eE][+-]?[0-9]+)?");

  /**
   * Constructor
   */
  public NumberMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Replaces numeric character content with boundary, precision, lexical, invalid and relative values",
           new CommonsArrayList <> (MutatorParam.optionalRepeatable (PARAM_MODE,
                                                                     "Comma separated variant kinds: boundary, precision, lexical, invalid, relative (default: all applicable)"),
                                    MutatorParam.optional (PARAM_TYPE,
                                                           "The number type: decimal (default), integer or double (also for float)"),
                                    MutatorParam.optional (PARAM_MIN_INCLUSIVE, "The inclusive lower limit"),
                                    MutatorParam.optional (PARAM_MAX_INCLUSIVE, "The inclusive upper limit"),
                                    MutatorParam.optional (PARAM_MIN_EXCLUSIVE, "The exclusive lower limit"),
                                    MutatorParam.optional (PARAM_MAX_EXCLUSIVE, "The exclusive upper limit"),
                                    MutatorParam.optional (PARAM_TOTAL_DIGITS, "The maximum number of digits"),
                                    MutatorParam.optional (PARAM_FRACTION_DIGITS,
                                                           "The maximum number of fraction digits")));
  }

  /**
   * A limit of the value space.
   *
   * @param key
   *        The parameter key, used as variant name.
   * @param value
   *        The limit.
   * @param lower
   *        <code>true</code> for a lower limit.
   * @param inclusive
   *        <code>true</code> if the limit itself is allowed.
   */
  private record Limit (@NonNull @Nonempty String key, @NonNull BigDecimal value, boolean lower, boolean inclusive)
  {}

  @Nullable
  private static BigDecimal _parse (@NonNull final String sType, @NonNull final String sValue)
  {
    final String s = XmlWhitespace.trimXmlWhitespace (sValue);
    final Pattern aPattern = switch (sType)
    {
      case TYPE_INTEGER -> PATTERN_INTEGER;
      case TYPE_DOUBLE -> PATTERN_DOUBLE;
      default -> PATTERN_DECIMAL;
    };
    if (!aPattern.matcher (s).matches ())
      return null;
    try
    {
      final BigDecimal ret = new BigDecimal (s);
      // Far beyond the range of double, and the plain string would be huge
      return Math.abs (ret.scale ()) > MAX_ABS_SCALE ? null : ret;
    }
    catch (final NumberFormatException ex)
    {
      // Exponent out of range
      return null;
    }
  }

  @Nullable
  private static Limit _getLimit (@NonNull final IMutationContext aCtx,
                                  @NonNull final String sType,
                                  @NonNull final String sKey,
                                  final boolean bLower,
                                  final boolean bInclusive,
                                  @Nullable final String sSchemaValue)
  {
    if (!aCtx.getParameters ().has (sKey))
    {
      if (sSchemaValue == null)
        return null;
      final BigDecimal aSchemaValue = _parse (sType, sSchemaValue);
      if (aSchemaValue == null)
      {
        // E.g. INF as bound of a double
        aCtx.warn ("The schema facet '" + sKey + "' with the value '" + sSchemaValue + "' is not a finite " + sType +
                   " number and is not used");
        return null;
      }
      return new Limit (sKey, aSchemaValue, bLower, bInclusive);
    }
    final String sValue = aCtx.getParameters ().getFirst (sKey);
    final BigDecimal aValue = sValue == null ? null : _parse (sType, sValue);
    if (aValue == null)
    {
      aCtx.error ("Invalid value '" + sValue + "' of key '" + sKey + "'. A finite " + sType + " number is required");
      return null;
    }
    return new Limit (sKey, aValue, bLower, bInclusive);
  }

  /**
   * @param sBuiltinType
   *        The local name of a built-in XML Schema type.
   * @return The number type to use for it, or <code>null</code> if it is not numeric.
   */
  @Nullable
  private static String _getSchemaNumberType (@NonNull final String sBuiltinType)
  {
    return switch (sBuiltinType)
    {
      case "decimal" -> TYPE_DECIMAL;
      case "integer",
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
           "positiveInteger" -> TYPE_INTEGER;
      case "double", "float" -> TYPE_DOUBLE;
      default -> null;
    };
  }

  @NonNull
  private static String _format (@NonNull final BigDecimal aValue)
  {
    return aValue.toPlainString ();
  }

  @NonNull
  private static String _repeat1 (final int nCount)
  {
    return "1".repeat (nCount);
  }

  private static void _addBoundary (@NonNull final ICommonsList <NewValue> aValues,
                                    @NonNull final String sType,
                                    @NonNull final ICommonsList <Limit> aLimits,
                                    @Nullable final Integer aFractionDigits)
  {
    for (final Limit aLimit : aLimits)
    {
      final int nScale = aFractionDigits != null ? aFractionDigits.intValue () : Math.max (0, aLimit.value ().scale ());
      final BigDecimal aUnit = BigDecimal.ONE.scaleByPowerOfTen (-nScale);
      // The first value outside or inside the limit, away from the limit
      final BigDecimal aNext = aLimit.lower () == aLimit.inclusive () ? aLimit.value ().subtract (aUnit)
                                                                       : aLimit.value ().add (aUnit);
      final String sNextName = (aLimit.lower () == aLimit.inclusive () ? "below " : "above ") + aLimit.key ();
      // An exclusive limit itself and the value beyond an inclusive limit violate it
      aValues.add (new NewValue (aLimit.key (), _format (aLimit.value ()), !aLimit.inclusive ()));
      aValues.add (new NewValue (sNextName, _format (aNext), aLimit.inclusive ()));
    }
    if (TYPE_DOUBLE.equals (sType))
    {
      if (aLimits.containsAny (Limit::lower))
        aValues.add (new NewValue ("negative infinity", "-INF", true));
      if (aLimits.containsAny (x -> !x.lower ()))
        aValues.add (new NewValue ("positive infinity", "INF", true));
      // Whether NaN satisfies a bound differs between the XML Schema versions
      aValues.add (new NewValue ("not a number", "NaN"));
    }
  }

  @NonNull
  private static BigDecimal _withFractionDigits (@NonNull final BigDecimal aValue, final int nDigits)
  {
    final BigDecimal aIntPart = aValue.setScale (0, RoundingMode.DOWN);
    if (nDigits == 0)
      return aIntPart;
    // Last fraction digit is 1, so that no trailing zero can be dropped
    final BigDecimal aLast = BigDecimal.ONE.scaleByPowerOfTen (-nDigits);
    return aValue.signum () < 0 ? aIntPart.subtract (aLast) : aIntPart.add (aLast);
  }

  @NonNull
  private static String _withTotalDigits (@NonNull final BigDecimal aValue,
                                          final int nTotalDigits,
                                          @Nullable final Integer aFractionDigits)
  {
    final int nFraction = aFractionDigits == null ? 0 : Math.min (aFractionDigits.intValue (), nTotalDigits);
    final int nInt = nTotalDigits - nFraction;
    final String sInt = nInt == 0 ? "0" : _repeat1 (nInt);
    return (aValue.signum () < 0 ? "-" : "") + sInt + (nFraction > 0 ? "." + _repeat1 (nFraction) : "");
  }

  private static void _addPrecision (@NonNull final ICommonsList <NewValue> aValues,
                                     @NonNull final BigDecimal aValue,
                                     @Nullable final Integer aTotalDigits,
                                     @Nullable final Integer aFractionDigits,
                                     final boolean bFractionVariants)
  {
    if (bFractionVariants && aFractionDigits != null)
    {
      final int f = aFractionDigits.intValue ();
      aValues.add (new NewValue ("fraction-digits " + f, _format (_withFractionDigits (aValue, f))));
      aValues.add (new NewValue ("fraction-digits " + (f + 1), _format (_withFractionDigits (aValue, f + 1)), true));
    }
    if (aTotalDigits != null)
    {
      final int t = aTotalDigits.intValue ();
      // One more integer digit for the too long value, so that fraction-digits stays fulfilled
      aValues.add (new NewValue ("total-digits " + t, _withTotalDigits (aValue, t, aFractionDigits)));
      aValues.add (new NewValue ("total-digits " + (t + 1),
                                 (aValue.signum () < 0 ? "-1" : "1") + _withTotalDigits (aValue.abs (), t, aFractionDigits),
                                 true));
    }
  }

  private static void _addLexical (@NonNull final ICommonsList <NewValue> aValues,
                                   @NonNull final String sType,
                                   @NonNull final BigDecimal aValue)
  {
    final BigDecimal aAbs = aValue.abs ();
    final String sSign = aValue.signum () < 0 ? "-" : "";
    final String sAbs = _format (aAbs);
    final boolean bIntegral = aAbs.signum () == 0 || aAbs.stripTrailingZeros ().scale () <= 0;
    aValues.add (new NewValue ("leading zeros", sSign + "00" + sAbs));
    if (aValue.signum () >= 0)
      aValues.add (new NewValue ("plus sign", "+" + sAbs));
    if (aValue.signum () == 0)
      aValues.add (new NewValue ("negative zero", "-" + sAbs));
    if (!TYPE_INTEGER.equals (sType))
    {
      aValues.add (new NewValue ("trailing zeros", sSign + sAbs + (aAbs.scale () > 0 ? "00" : ".00")));
      if (aAbs.compareTo (BigDecimal.ONE) < 0 && aAbs.scale () > 0)
        aValues.add (new NewValue ("no integer digits", sSign + sAbs.substring (1)));
      if (bIntegral)
        aValues.add (new NewValue ("no fraction digits", sSign + _format (aAbs.setScale (0, RoundingMode.DOWN)) + "."));
    }
    if (TYPE_DOUBLE.equals (sType))
    {
      final BigDecimal aStripped = aAbs.signum () == 0 ? BigDecimal.ZERO : aAbs.stripTrailingZeros ();
      final String sDigits = aStripped.unscaledValue ().toString ();
      final int nExponent = sDigits.length () - 1 - aStripped.scale ();
      final String sMantissa = sDigits.length () == 1 ? sDigits + ".0" : sDigits.charAt (0) + "." + sDigits.substring (1);
      aValues.add (new NewValue ("exponent", sSign + sMantissa + "E" + nExponent));
      aValues.add (new NewValue ("integer mantissa", sSign + sDigits + "e" + -aStripped.scale ()));
    }
  }

  private static void _addInvalid (@NonNull final ICommonsList <NewValue> aValues,
                                   @NonNull final String sType,
                                   final boolean bTypeStated)
  {
    final ICommonsList <NewValue> aInvalid = new CommonsArrayList <> ();
    aInvalid.add (new NewValue ("decimal comma", "1,5"));
    aInvalid.add (new NewValue ("thousands separator", "1,000"));
    aInvalid.add (new NewValue ("space separator", "1 000"));
    aInvalid.add (new NewValue ("double sign", "+-1"));
    aInvalid.add (new NewValue ("trailing sign", "1+"));
    aInvalid.add (new NewValue ("letter", "1a"));
    aInvalid.add (new NewValue ("hexadecimal", "0x1A"));
    // ARABIC-INDIC DIGIT ONE, TWO, THREE
    aInvalid.add (new NewValue ("arabic-indic digits", "\u0661\u0662\u0663"));
    // FULLWIDTH DIGIT ONE, TWO, THREE
    aInvalid.add (new NewValue ("fullwidth digits", "\uFF11\uFF12\uFF13"));
    aInvalid.add (new NewValue ("empty", ""));
    if (TYPE_DOUBLE.equals (sType))
    {
      aInvalid.add (new NewValue ("incomplete exponent", "1E"));
      aInvalid.add (new NewValue ("lower case infinity", "inf"));
      aInvalid.add (new NewValue ("word infinity", "Infinity"));
      aInvalid.add (new NewValue ("lower case not a number", "nan"));
    }
    else
    {
      aInvalid.add (new NewValue ("exponent", "1E3"));
      aInvalid.add (new NewValue ("infinity", "INF"));
      aInvalid.add (new NewValue ("not a number", "NaN"));
      if (TYPE_INTEGER.equals (sType))
        aInvalid.add (new NewValue ("decimal point", "1.0"));
    }
    // Only a stated type (parameter or schema) makes them certainly invalid, not the default one
    for (final NewValue aValue : aInvalid)
      aValues.add (new NewValue (aValue.name (), aValue.value (), bTypeStated));
  }

  private static void _addRelative (@NonNull final ICommonsList <NewValue> aValues, @NonNull final BigDecimal aValue)
  {
    aValues.add (new NewValue ("plus one", _format (aValue.add (BigDecimal.ONE))));
    aValues.add (new NewValue ("minus one", _format (aValue.subtract (BigDecimal.ONE))));
    aValues.add (new NewValue ("times ten", _format (aValue.multiply (BigDecimal.TEN))));
    aValues.add (new NewValue ("negated", _format (aValue.negate ())));
    aValues.add (new NewValue ("zero", _format (BigDecimal.ZERO.setScale (Math.max (0, aValue.scale ())))));
  }

  @Override
  @Nullable
  protected ICommonsList <NewValue> getNewValues (@NonNull final IMutationContext aCtx,
                                                  @NonNull final IMutationTarget aTarget,
                                                  @NonNull final String sCurrentValue)
  {
    final boolean bExplicitModes = aCtx.getParameters ().has (PARAM_MODE);
    final ICommonsList <String> aModes = getKeywords (aCtx, PARAM_MODE, ALL_MODES, ALL_MODES);
    final ICommonsList <String> aType = getKeywords (aCtx,
                                                     PARAM_TYPE,
                                                     new CommonsArrayList <> (TYPE_DECIMAL, TYPE_INTEGER, TYPE_DOUBLE),
                                                     new CommonsArrayList <> (TYPE_DECIMAL));
    final Integer aTotalDigitsParam = getInteger (aCtx, PARAM_TOTAL_DIGITS, 0, 1);
    final Integer aFractionDigitsParam = getInteger (aCtx, PARAM_FRACTION_DIGITS, 0, 0);
    if (aModes == null || aType == null || aTotalDigitsParam == null || aFractionDigitsParam == null)
      return null;
    if (aType.size () != 1)
    {
      aCtx.error ("The key '" + PARAM_TYPE + "' requires exactly one value");
      return null;
    }
    String sType = aType.getFirstOrNull ();

    // Parameters win, the schema provides what they leave open
    SchemaTypeInfo aSchema = aCtx.getSchemaTypeInfo (aTarget);
    if (aSchema != null)
    {
      final String sSchemaType = _getSchemaNumberType (aSchema.builtinType ());
      if (sSchemaType == null)
      {
        aCtx.warn ("The schema type '" + aSchema.typeName () + "' of " + aTarget.getDisplayName () +
                   " is not numeric (it is based on 'xs:" + aSchema.builtinType () + "'), so its facets are not used");
        aSchema = null;
      }
      else
        if (!aCtx.getParameters ().has (PARAM_TYPE))
          sType = sSchemaType;
    }

    final boolean bTypeStated = aCtx.getParameters ().has (PARAM_TYPE) || aSchema != null;
    final boolean bTotalDigitsParam = aCtx.getParameters ().has (PARAM_TOTAL_DIGITS);
    final boolean bFractionDigitsParam = aCtx.getParameters ().has (PARAM_FRACTION_DIGITS);
    Integer aTotalDigits = bTotalDigitsParam ? aTotalDigitsParam : aSchema != null ? aSchema.totalDigits () : null;
    Integer aFractionDigits = bFractionDigitsParam ? aFractionDigitsParam
                                                   : aSchema != null ? aSchema.fractionDigits () : null;
    if (TYPE_DOUBLE.equals (sType))
    {
      if (bTotalDigitsParam || bFractionDigitsParam)
      {
        aCtx.error ("The keys '" + PARAM_TOTAL_DIGITS + "' and '" + PARAM_FRACTION_DIGITS +
                    "' cannot be used with the type '" + TYPE_DOUBLE + "'");
        return null;
      }
      aTotalDigits = null;
      aFractionDigits = null;
    }
    if (TYPE_INTEGER.equals (sType))
    {
      if (bFractionDigitsParam && aFractionDigits.intValue () != 0)
      {
        aCtx.error ("The type '" + TYPE_INTEGER + "' only allows the value 0 for '" + PARAM_FRACTION_DIGITS + "'");
        return null;
      }
      aFractionDigits = Integer.valueOf (0);
    }
    if (aTotalDigits != null && aFractionDigits != null && aFractionDigits.intValue () > aTotalDigits.intValue ())
    {
      aCtx.error ("The value of '" + PARAM_FRACTION_DIGITS + "' is larger than the value of '" +
                  PARAM_TOTAL_DIGITS +
                  "'");
      return null;
    }

    // A side with a parameter does not use the schema
    final boolean bLowerParam = aCtx.getParameters ().has (PARAM_MIN_INCLUSIVE) ||
                                aCtx.getParameters ().has (PARAM_MIN_EXCLUSIVE);
    final boolean bUpperParam = aCtx.getParameters ().has (PARAM_MAX_INCLUSIVE) ||
                                aCtx.getParameters ().has (PARAM_MAX_EXCLUSIVE);
    final SchemaTypeInfo aLowerSchema = bLowerParam ? null : aSchema;
    final SchemaTypeInfo aUpperSchema = bUpperParam ? null : aSchema;
    final Limit aMinIncl = _getLimit (aCtx,
                                      sType,
                                      PARAM_MIN_INCLUSIVE,
                                      true,
                                      true,
                                      aLowerSchema == null ? null : aLowerSchema.minInclusive ());
    final Limit aMinExcl = _getLimit (aCtx,
                                      sType,
                                      PARAM_MIN_EXCLUSIVE,
                                      true,
                                      false,
                                      aLowerSchema == null ? null : aLowerSchema.minExclusive ());
    final Limit aMaxIncl = _getLimit (aCtx,
                                      sType,
                                      PARAM_MAX_INCLUSIVE,
                                      false,
                                      true,
                                      aUpperSchema == null ? null : aUpperSchema.maxInclusive ());
    final Limit aMaxExcl = _getLimit (aCtx,
                                      sType,
                                      PARAM_MAX_EXCLUSIVE,
                                      false,
                                      false,
                                      aUpperSchema == null ? null : aUpperSchema.maxExclusive ());
    if (aCtx.getParameters ().has (PARAM_MIN_INCLUSIVE) && aMinIncl == null ||
        aCtx.getParameters ().has (PARAM_MIN_EXCLUSIVE) && aMinExcl == null ||
        aCtx.getParameters ().has (PARAM_MAX_INCLUSIVE) && aMaxIncl == null ||
        aCtx.getParameters ().has (PARAM_MAX_EXCLUSIVE) && aMaxExcl == null)
      return null;
    if (aMinIncl != null && aMinExcl != null || aMaxIncl != null && aMaxExcl != null)
    {
      aCtx.error ("Only one inclusive or exclusive limit per side is allowed");
      return null;
    }
    final Limit aMin = aMinIncl != null ? aMinIncl : aMinExcl;
    final Limit aMax = aMaxIncl != null ? aMaxIncl : aMaxExcl;
    if (aMin != null && aMax != null && aMin.value ().compareTo (aMax.value ()) > 0)
    {
      aCtx.error ("The value of '" + aMin.key () + "' is larger than the value of '" + aMax.key () + "'");
      return null;
    }
    final ICommonsList <Limit> aLimits = new CommonsArrayList <> ();
    if (aMin != null)
      aLimits.add (aMin);
    if (aMax != null)
      aLimits.add (aMax);

    // Modes without the information they need are skipped if not requested explicitly
    final boolean bHasPrecision = aTotalDigits != null ||
                                  bFractionDigitsParam ||
                                  aFractionDigits != null && !TYPE_INTEGER.equals (sType);
    if (aLimits.isEmpty () || !bHasPrecision)
    {
      if (bExplicitModes)
      {
        if (aLimits.isEmpty () && aModes.contains (MODE_BOUNDARY))
        {
          aCtx.error ("The mode '" + MODE_BOUNDARY + "' requires at least one of the keys '" + PARAM_MIN_INCLUSIVE +
                      "', '" + PARAM_MAX_INCLUSIVE + "', '" + PARAM_MIN_EXCLUSIVE + "' and '" + PARAM_MAX_EXCLUSIVE +
                      "', or a schema type with bounds");
          return null;
        }
        if (!bHasPrecision && aModes.contains (MODE_PRECISION))
        {
          aCtx.error ("The mode '" + MODE_PRECISION + "' requires at least one of the keys '" + PARAM_TOTAL_DIGITS +
                      "' and '" + PARAM_FRACTION_DIGITS + "', or a schema type with digit facets");
          return null;
        }
      }
      else
      {
        if (aLimits.isEmpty ())
          aModes.remove (MODE_BOUNDARY);
        if (!bHasPrecision)
          aModes.remove (MODE_PRECISION);
      }
    }

    final BigDecimal aValue = _parse (sType, sCurrentValue);
    if (aValue == null && (aModes.contains (MODE_PRECISION) ||
                           aModes.contains (MODE_LEXICAL) ||
                           aModes.contains (MODE_RELATIVE)))
    {
      aCtx.error ("The current value '" + getDisplayValue (sCurrentValue) + "' of " + aTarget.getDisplayName () +
                  " is not a finite " + sType + " number. Only the modes '" + MODE_BOUNDARY + "' and '" +
                  MODE_INVALID + "' can be used");
      return null;
    }

    final ICommonsList <NewValue> aAll = new CommonsArrayList <> ();
    for (final String sMode : aModes)
      switch (sMode)
      {
        case MODE_BOUNDARY -> _addBoundary (aAll, sType, aLimits, aFractionDigits);
        case MODE_PRECISION -> _addPrecision (aAll,
                                                     aValue,
                                                     aTotalDigits,
                                                     aFractionDigits,
                                                     !TYPE_INTEGER.equals (sType));
        case MODE_LEXICAL -> _addLexical (aAll, sType, aValue);
        case MODE_INVALID -> _addInvalid (aAll, sType, bTypeStated);
        case MODE_RELATIVE -> _addRelative (aAll, aValue);
        default -> throw new IllegalStateException ("Unexpected mode '" + sMode + "'");
      }

    // The first variant of a value is kept; it is known to be invalid if any variant of the value is
    final ICommonsMap <String, Integer> aSeen = new CommonsHashMap <> ();
    final ICommonsList <NewValue> ret = new CommonsArrayList <> ();
    for (final NewValue aNewValue : aAll)
      if (!aNewValue.value ().equals (sCurrentValue))
      {
        final Integer aIndex = aSeen.get (aNewValue.value ());
        if (aIndex == null)
        {
          aSeen.put (aNewValue.value (), Integer.valueOf (ret.size ()));
          ret.add (aNewValue);
        }
        else
          if (aNewValue.knownInvalid ())
          {
            final NewValue aFirst = ret.get (aIndex.intValue ());
            ret.set (aIndex.intValue (), new NewValue (aFirst.name (), aFirst.value (), true));
          }
      }
    return ret;
  }
}
