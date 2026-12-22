package cn.darkjrong.mybatis.generator.codegen;

import cn.darkjrong.mybatis.generator.common.domain.ColumnOverride;
import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.generator.config.IConfigBuilder;
import com.baomidou.mybatisplus.generator.config.INameConvert;
import com.baomidou.mybatisplus.generator.config.StrategyConfig;
import com.baomidou.mybatisplus.generator.config.po.TableField;
import com.baomidou.mybatisplus.generator.config.po.TableInfo;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/**
 * 支持自定义列属性覆盖的名称转换器
 *
 * <p>用于替代 mybatis-plus-generator 3.5.1 中通过同包同名类覆盖
 * {@code Entity}/{@code IDatabaseQuery}/{@code ConfigBuilder} 实现的列属性覆盖逻辑。</p>
 *
 * @author Rong.Jia
 */
public class ColumnOverrideNameConvert implements INameConvert {

    private final IConfigBuilder<StrategyConfig> strategyConfigBuilder;

    private INameConvert delegate;

    private final Map<String, String> propertyOverrides = new HashMap<>();

    public ColumnOverrideNameConvert(IConfigBuilder<StrategyConfig> strategyConfigBuilder,
                                     Collection<ColumnOverride> columnOverrides) {
        this.strategyConfigBuilder = strategyConfigBuilder;
        if (CollectionUtil.isNotEmpty(columnOverrides)) {
            for (ColumnOverride columnOverride : columnOverrides) {
                if (columnOverride != null
                        && StrUtil.isNotBlank(columnOverride.getColumnName())
                        && StrUtil.isNotBlank(columnOverride.getJavaProperty())) {
                    propertyOverrides.put(columnOverride.getColumnName(), columnOverride.getJavaProperty());
                }
            }
        }
    }

    private INameConvert getDelegate() {
        if (delegate == null) {
            delegate = new INameConvert.DefaultNameConvert(strategyConfigBuilder.build());
        }
        return delegate;
    }

    @Override
    public String entityNameConvert(TableInfo tableInfo) {
        return getDelegate().entityNameConvert(tableInfo);
    }

    @Override
    public String propertyNameConvert(TableField field) {
        String javaProperty = propertyOverrides.get(field.getName());
        return StrUtil.isNotBlank(javaProperty) ? javaProperty : getDelegate().propertyNameConvert(field);
    }
}
